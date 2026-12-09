package com.khp.outline.manager

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegateMarker
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.UsageSampleDao
import com.khp.outline.manager.data.UsageSampleEntity
import com.khp.outline.manager.data.KeyDao
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SaleDao
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.SecureStore
import com.khp.outline.manager.data.ServerDao
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.repository.OutlineRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

/**
 * v1.0.8: Change server / Move key at the repository level, against two
 * MockWebServer Outline servers (SG source, JP target) with an in-memory
 * fake Room database. No real server, no Android framework beyond the
 * MockContext stub the fake SecureStore needs for its constructor.
 *
 * The sale ledger is the fake SaleDao's insert log: a move must NEVER
 * record a sale, so every test asserts it stayed empty.
 */
class MoveKeyRepositoryTest {

    // ---------- in-memory fakes ----------

    private class FakeServerDao : ServerDao {
        val rows = LinkedHashMap<String, ServerEntity>()
        override fun observeAll(): Flow<List<ServerEntity>> = flowOf(rows.values.toList())
        override suspend fun getById(id: String): ServerEntity? = rows[id]
        override suspend fun getAll(): List<ServerEntity> = rows.values.toList()
        override suspend fun upsert(server: ServerEntity) { rows[server.id] = server }
        override suspend fun delete(id: String) { rows.remove(id) }
    }

    private class FakeKeyDao : KeyDao {
        val rows = LinkedHashMap<Pair<String, String>, KeyEntity>()
        override fun observeForServer(serverId: String): Flow<List<KeyEntity>> =
            flowOf(rows.values.filter { it.serverId == serverId })
        override suspend fun getForServer(serverId: String): List<KeyEntity> =
            rows.values.filter { it.serverId == serverId }
        override fun observeAll(): Flow<List<KeyEntity>> = flowOf(rows.values.toList())
        override suspend fun getAll(): List<KeyEntity> = rows.values.toList()
        override suspend fun upsertAll(keys: List<KeyEntity>) { keys.forEach { upsert(it) } }
        override suspend fun upsert(key: KeyEntity) { rows[key.serverId to key.keyId] = key }
        override suspend fun deleteNotIn(serverId: String, keepIds: List<String>) {
            rows.keys.filter { it.first == serverId && it.second !in keepIds }.forEach { rows.remove(it) }
        }
        override suspend fun deleteForServer(serverId: String) {
            rows.keys.filter { it.first == serverId }.forEach { rows.remove(it) }
        }
        override suspend fun deleteKey(serverId: String, keyId: String) {
            rows.remove(serverId to keyId)
        }
    }

    private class FakeSaleDao : SaleDao {
        val inserted = mutableListOf<SaleRecord>()
        private var nextId = 1L
        override suspend fun insert(sale: SaleRecord): Long {
            inserted += sale.copy(id = nextId++)
            return nextId - 1
        }
        override suspend fun getForDay(serverId: String, dayStartMs: Long, dayEndMs: Long): List<SaleRecord> =
            inserted.filter { it.serverId == serverId && it.createdAtEpochMs in dayStartMs until dayEndMs }
        override suspend fun getDays(): List<Long> = emptyList()
        override suspend fun getDaysForServer(serverId: String): List<Long> = emptyList()
        override suspend fun deleteForKey(serverId: String, keyId: String) {
            inserted.removeAll { it.serverId == serverId && it.keyId == keyId }
        }
        override suspend fun getAll(): List<SaleRecord> = inserted.toList()
        override fun observeAll(): Flow<List<SaleRecord>> = flowOf(inserted.toList())
        override suspend fun updateDontCountForKey(serverId: String, keyId: String, dontCount: Boolean) {
            for (i in inserted.indices) {
                val sale = inserted[i]
                if (sale.serverId == serverId && sale.keyId == keyId) {
                    inserted[i] = sale.copy(dontCount = dontCount)
                }
            }
        }
    }

    private class FakeAppDatabase(
        private val servers: ServerDao,
        private val keys: KeyDao,
        private val sales: SaleDao,
    ) : AppDatabase() {
        override fun serverDao(): ServerDao = servers
        override fun keyDao(): KeyDao = keys
        override fun saleDao(): SaleDao = sales
        override fun usageSampleDao(): UsageSampleDao = object : UsageSampleDao {
            override suspend fun insertAll(samples: List<UsageSampleEntity>) {}
            override suspend fun getSince(sinceMs: Long): List<UsageSampleEntity> = emptyList()
            override suspend fun deleteOlderThan(cutoffMs: Long) {}
            override suspend fun deleteForKey(serverId: String, keyId: String) {}
            override suspend fun deleteForServer(serverId: String) {}
        }
        override fun createOpenDelegate(): RoomOpenDelegateMarker =
            throw UnsupportedOperationException("fake db has no sqlite delegate")
        override fun createInvalidationTracker(): InvalidationTracker =
            throw UnsupportedOperationException("fake db has no invalidation tracker")
        override fun clearAllTables() =
            throw UnsupportedOperationException("fake db has no tables to clear")
    }

    private class FakeSecureStore(private val urls: Map<String, String>) : SecureStore(null) {
        override fun getApiUrl(serverId: String): String? = urls[serverId]
    }

    // ---------- fake Outline server (MockWebServer dispatcher) ----------

    private class FakeOutlineServer(private val displayName: String) : Dispatcher() {
        data class FakeKey(val id: String, var name: String, var password: String, var limitBytes: Long?)

        val keys = LinkedHashMap<String, FakeKey>()
        val traffic = mutableMapOf<String, Long>()
        var failCreate = false
        var failDelete = false
        var ignorePassword = false
        var badAccessUrlFor: String? = null
        private var nextId = 100

        fun seed(name: String, password: String, limitBytes: Long?, trafficBytes: Long): FakeKey {
            val key = FakeKey((nextId++).toString(), name, password, limitBytes)
            keys[key.id] = key
            traffic[key.id] = trafficBytes
            return key
        }

        fun accessUrl(key: FakeKey): String =
            SsLink.build("chacha20-ietf-poly1305", key.password, "127.0.0.1", 8388, "/?outline=1", key.name)

        private fun keyJson(key: FakeKey): JSONObject = JSONObject().apply {
            put("id", key.id)
            put("name", key.name)
            put("accessUrl", if (key.id == badAccessUrlFor) "not-a-link" else accessUrl(key))
            put("password", key.password)
            if (key.limitBytes != null) put("dataLimit", JSONObject().put("bytes", key.limitBytes!!))
        }

        override fun dispatch(request: RecordedRequest): MockResponse {
            val path = (request.path ?: "").substringBefore('?')
            val parts = path.trim('/').split('/').filter { it.isNotEmpty() }
            if (parts.isEmpty() || parts[0] != "SECRET") return MockResponse().setResponseCode(404)
            val rest = parts.drop(1)
            return when (request.method) {
                "GET" -> when (rest) {
                    listOf("server") -> MockResponse().setResponseCode(200).setBody(
                        JSONObject().put("name", displayName).put("serverId", "mock").toString(),
                    )
                    listOf("access-keys") -> {
                        val arr = JSONArray()
                        keys.values.forEach { arr.put(keyJson(it)) }
                        MockResponse().setResponseCode(200).setBody(
                            JSONObject().put("accessKeys", arr).toString(),
                        )
                    }
                    listOf("metrics", "transfer") -> {
                        val obj = JSONObject()
                        traffic.forEach { (id, bytes) -> obj.put(id, bytes) }
                        MockResponse().setResponseCode(200).setBody(
                            JSONObject().put("bytesTransferredByUserId", obj).toString(),
                        )
                    }
                    else -> MockResponse().setResponseCode(404)
                }
                "POST" -> if (rest == listOf("access-keys")) {
                    if (failCreate) return MockResponse().setResponseCode(500)
                    val body = JSONObject(request.body.readUtf8())
                    val name = body.optString("name", "")
                    val wanted = body.optString("password", "").ifEmpty { null }
                    val password = if (ignorePassword) "server-picked-$nextId" else (wanted ?: "generated-$nextId")
                    val key = FakeKey((nextId++).toString(), name, password, null)
                    keys[key.id] = key
                    traffic[key.id] = 0L
                    MockResponse().setResponseCode(201).setBody(keyJson(key).toString())
                } else MockResponse().setResponseCode(404)
                "PUT" -> if (rest.size == 3 && rest[0] == "access-keys" && rest[2] == "data-limit") {
                    val key = keys[rest[1]] ?: return MockResponse().setResponseCode(404)
                    val body = JSONObject(request.body.readUtf8())
                    key.limitBytes = body.optJSONObject("limit")?.optLong("bytes")
                    MockResponse().setResponseCode(204)
                } else MockResponse().setResponseCode(404)
                "DELETE" -> when {
                    rest.size == 3 && rest[0] == "access-keys" && rest[2] == "data-limit" -> {
                        val key = keys[rest[1]] ?: return MockResponse().setResponseCode(404)
                        key.limitBytes = null
                        MockResponse().setResponseCode(204)
                    }
                    rest.size == 2 && rest[0] == "access-keys" -> {
                        if (failDelete) return MockResponse().setResponseCode(500)
                        if (keys.remove(rest[1]) == null) return MockResponse().setResponseCode(404)
                        MockResponse().setResponseCode(204)
                    }
                    else -> MockResponse().setResponseCode(404)
                }
                else -> MockResponse().setResponseCode(404)
            }
        }
    }

    // ---------- fixture ----------

    private val createdAt: Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2026)
        set(Calendar.MONTH, Calendar.DECEMBER)
        set(Calendar.DAY_OF_MONTH, 9)
        set(Calendar.HOUR_OF_DAY, 10)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    /** Night 12:00 of 9 Jan 2027 (midnight ending that day). */
    private val expiresAt: Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2027)
        set(Calendar.MONTH, Calendar.JANUARY)
        set(Calendar.DAY_OF_MONTH, 10)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private lateinit var sourceServer: MockWebServer
    private lateinit var targetServer: MockWebServer
    private lateinit var sourceApi: FakeOutlineServer
    private lateinit var targetApi: FakeOutlineServer
    private lateinit var fakeKeys: FakeKeyDao
    private lateinit var fakeSales: FakeSaleDao
    private lateinit var repo: OutlineRepository

    @Before
    fun setUp() {
        sourceApi = FakeOutlineServer("SG-FREE")
        targetApi = FakeOutlineServer("JP-FREE")
        sourceServer = MockWebServer().apply { dispatcher = sourceApi; start() }
        targetServer = MockWebServer().apply { dispatcher = targetApi; start() }
        val servers = FakeServerDao()
        fakeKeys = FakeKeyDao()
        fakeSales = FakeSaleDao()
        val db = FakeAppDatabase(servers, fakeKeys, fakeSales)
        val urls = mapOf(
            "sg" to sourceServer.url("/SECRET").toString().trimEnd('/'),
            "jp" to targetServer.url("/SECRET").toString().trimEnd('/'),
        )
        repo = OutlineRepository(OutlineApi(), db, FakeSecureStore(urls))
        runBlocking {
            servers.upsert(
                ServerEntity(
                    id = "sg", displayName = "SG-FREE", trustSelfSigned = false,
                    certSha256 = null, shareDomain = null, serverName = "SG-FREE", createdAt = 0L,
                ),
            )
            servers.upsert(
                ServerEntity(
                    id = "jp", displayName = "JP-FREE", trustSelfSigned = false,
                    certSha256 = null, shareDomain = null, serverName = "JP-FREE", createdAt = 0L,
                ),
            )
        }
    }

    @After
    fun tearDown() {
        sourceServer.shutdown()
        targetServer.shutdown()
    }

    /** Seed one key on the SG mock AND in the local cache, with full meta. */
    private fun seedSourceKey(
        name: String = "Aung",
        password: String = "pw-aung-1",
        limitBytes: Long? = 400_000_000_000L,
        trafficBytes: Long = 100_000_000_000L,
    ): String {
        val mock = sourceApi.seed(name, password, limitBytes, trafficBytes)
        runBlocking {
            fakeKeys.upsert(
                KeyEntity(
                    serverId = "sg", keyId = mock.id, name = name,
                    accessUrl = sourceApi.accessUrl(mock),
                    trafficBytes = trafficBytes, dataLimitBytes = limitBytes,
                    expiresAtEpochMs = expiresAt, isCredit = true, priceKs = 4_000L,
                    paidAtEpochMs = null, updatedAt = 0L, createdAtEpochMs = createdAt,
                    dontCount = false, isTelegram = true, isViber = false,
                ),
            )
        }
        return mock.id
    }

    private fun sourceKeys(): List<KeyEntity> = runBlocking { fakeKeys.getForServer("sg") }
    private fun targetKeys(): List<KeyEntity> = runBlocking { fakeKeys.getForServer("jp") }

    // ---------- tests ----------

    @Test
    fun moveSuccessCopiesMetaSetsRemainingLimitDeletesSourceAndRecordsNoSale() {
        val keyId = seedSourceKey()
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertTrue(result is OutlineRepository.MoveResult.Success)
        val newId = (result as OutlineRepository.MoveResult.Success).newKeyId

        // Target server: same name + password, REMAINING limit (400-100=300 GB).
        val targetMock = targetApi.keys.values.single()
        assertEquals(newId, targetMock.id)
        assertEquals("Aung", targetMock.name)
        assertEquals("pw-aung-1", targetMock.password)
        assertEquals(300_000_000_000L, targetMock.limitBytes)

        // Source server + cache: the old key is gone.
        assertTrue(sourceApi.keys.isEmpty())
        assertTrue(sourceKeys().isEmpty())

        // Local target row: full meta copied, ORIGINAL creation time kept,
        // movedFromServer records the source display name.
        val moved = targetKeys().single()
        assertEquals(newId, moved.keyId)
        assertEquals(expiresAt, moved.expiresAtEpochMs)
        assertTrue(moved.isCredit)
        assertEquals(4_000L, moved.priceKs)
        assertEquals(null, moved.paidAtEpochMs)
        assertEquals(createdAt, moved.createdAtEpochMs)
        assertTrue(moved.isTelegram)
        assertFalse(moved.isViber)
        assertEquals("SG-FREE", moved.movedFromServer)

        // A move is NEVER a sale.
        assertTrue(fakeSales.inserted.isEmpty())

        // A later refresh must NOT wipe the badge (server knows nothing
        // about it — same rule as createdAtEpochMs / dontCount / TG / VB).
        runBlocking { repo.refreshServer("jp") }
        assertEquals("SG-FREE", targetKeys().single().movedFromServer)
    }

    @Test
    fun moveSuccessWithNoLimitSetsNoLimit() {
        val keyId = seedSourceKey(limitBytes = null, trafficBytes = 50_000_000_000L)
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertTrue(result is OutlineRepository.MoveResult.Success)
        assertEquals(null, targetApi.keys.values.single().limitBytes)
        assertTrue(sourceApi.keys.isEmpty())
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun moveFailsWhenTargetNameExistsAndSourceUntouched() {
        val keyId = seedSourceKey()
        targetApi.seed("Aung", "pw-other-1", 200_000_000_000L, 0L)
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertEquals(
            OutlineRepository.MoveResult.CreateFailed(OutlineRepository.MoveFailure.NameExists),
            result,
        )
        // Source untouched, target unchanged (no second Aung created).
        assertEquals(1, sourceApi.keys.size)
        assertEquals(1, targetApi.keys.size)
        assertEquals("pw-other-1", targetApi.keys.values.single().password)
        assertEquals(1, sourceKeys().size)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun moveFailsWhenPasswordUnparsableAndTargetUntouched() {
        val keyId = seedSourceKey()
        sourceApi.badAccessUrlFor = keyId
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertEquals(
            OutlineRepository.MoveResult.CreateFailed(OutlineRepository.MoveFailure.PasswordUnparsable),
            result,
        )
        assertTrue(targetApi.keys.isEmpty())
        assertEquals(1, sourceKeys().size)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun moveCreateFailureKeepsSource() {
        val keyId = seedSourceKey()
        targetApi.failCreate = true
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertEquals(
            OutlineRepository.MoveResult.CreateFailed(OutlineRepository.MoveFailure.CreateError),
            result,
        )
        assertEquals(1, sourceApi.keys.size)
        assertTrue(targetApi.keys.isEmpty())
        assertEquals(1, sourceKeys().size)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun movePasswordMismatchDeletesBadKeyAndKeepsSource() {
        val keyId = seedSourceKey()
        targetApi.ignorePassword = true
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertEquals(
            OutlineRepository.MoveResult.CreateFailed(OutlineRepository.MoveFailure.PasswordMismatch),
            result,
        )
        // The wrong-password key the server created was deleted again.
        assertTrue(targetApi.keys.isEmpty())
        assertEquals(1, sourceApi.keys.size)
        assertEquals(1, sourceKeys().size)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun moveDeleteFailureReturnsDeleteFailedAndKeyOnBothServers() {
        val keyId = seedSourceKey()
        sourceApi.failDelete = true
        val result = runBlocking { repo.moveKey("sg", keyId, "jp") }
        assertTrue(result is OutlineRepository.MoveResult.DeleteFailed)
        val newId = (result as OutlineRepository.MoveResult.DeleteFailed).newKeyId
        // The key now exists on BOTH servers; the user can retry the delete.
        assertEquals(newId, targetApi.keys.values.single().id)
        assertEquals(1, sourceApi.keys.size)
        assertEquals(1, sourceKeys().size)
        assertEquals(1, targetKeys().size)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun moveToSameServerFailsAsNameExists() {
        val keyId = seedSourceKey()
        val result = runBlocking { repo.moveKey("sg", keyId, "sg") }
        assertEquals(
            OutlineRepository.MoveResult.CreateFailed(OutlineRepository.MoveFailure.NameExists),
            result,
        )
        assertEquals(1, sourceApi.keys.size)
        assertTrue(fakeSales.inserted.isEmpty())
    }
}
