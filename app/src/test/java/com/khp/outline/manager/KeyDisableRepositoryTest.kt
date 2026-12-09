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
import com.khp.outline.manager.domain.InMemoryRecentUseStore
import com.khp.outline.manager.domain.RecentUseEntry
import com.khp.outline.manager.domain.RecentUseStore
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * v1.0.13 item 2: enable / disable at the repository level, against a
 * MockWebServer Outline server with an in-memory fake Room database.
 *
 * The Outline Management API has NO enable/disable endpoint, so disable
 * is implemented as a 0-byte server data limit and enable restores the
 * remembered limit (or DELETEs the limit when the key had none). These
 * tests assert the exact server calls (the fake server records the
 * limit it was told) and the persisted local state — plus that
 * disabling never touches the sales ledger.
 */
class KeyDisableRepositoryTest {

    // ---------- in-memory fakes (same shape as MoveKeyRepositoryTest) ----------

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

    /** Pretends every key was recently used — the dot guard must still force grey for disabled keys. */
    private class AlwaysUsedStore : RecentUseStore {
        override fun get(key: String): RecentUseEntry? = RecentUseEntry(999L, true)
        override fun put(key: String, entry: RecentUseEntry) {}
        override fun remove(key: String) {}
    }

    // ---------- fake Outline server ----------

    private class FakeOutlineServer(private val displayName: String) : Dispatcher() {
        data class FakeKey(val id: String, var name: String, var password: String, var limitBytes: Long?)

        val keys = LinkedHashMap<String, FakeKey>()
        val traffic = mutableMapOf<String, Long>()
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
            put("accessUrl", accessUrl(key))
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
                    val body = JSONObject(request.body.readUtf8())
                    val name = body.optString("name", "")
                    val wanted = body.optString("password", "").ifEmpty { null }
                    val password = wanted ?: "generated-$nextId"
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

    private lateinit var server: MockWebServer
    private lateinit var fakeApi: FakeOutlineServer
    private lateinit var fakeKeys: FakeKeyDao
    private lateinit var fakeSales: FakeSaleDao
    private lateinit var fakeDb: FakeAppDatabase
    private lateinit var fakeStore: FakeSecureStore
    private lateinit var serverEntity: ServerEntity
    private lateinit var repo: OutlineRepository

    private val limit400Gb = 400_000_000_000L

    @Before
    fun setUp() {
        fakeApi = FakeOutlineServer("SG-FREE")
        server = MockWebServer().apply { dispatcher = fakeApi; start() }
        val servers = FakeServerDao()
        fakeKeys = FakeKeyDao()
        fakeSales = FakeSaleDao()
        fakeDb = FakeAppDatabase(servers, fakeKeys, fakeSales)
        fakeStore = FakeSecureStore(mapOf("sg" to server.url("/SECRET").toString().trimEnd('/')))
        serverEntity = ServerEntity(
            id = "sg", displayName = "SG-FREE", trustSelfSigned = false,
            certSha256 = null, shareDomain = null, serverName = "SG-FREE", createdAt = 0L,
        )
        repo = OutlineRepository(OutlineApi(), fakeDb, fakeStore, InMemoryRecentUseStore())
        runBlocking {
            servers.upsert(serverEntity)
            fakeApi.seed("Alice", "pw-alice", limit400Gb, 0L)
            fakeApi.seed("Bob", "pw-bob", null, 0L)
            assertTrue(repo.refreshServer("sg").isSuccess)
        }
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun entity(keyId: String): KeyEntity = runBlocking {
        fakeKeys.getForServer("sg").first { it.keyId == keyId }
    }

    private fun aliceId(): String = runBlocking {
        fakeKeys.getForServer("sg").first { it.name == "Alice" }.keyId
    }

    private fun bobId(): String = runBlocking {
        fakeKeys.getForServer("sg").first { it.name == "Bob" }.keyId
    }

    // ---------- disable / enable ----------

    @Test
    fun `disable sets server limit 0 and persists state`() = runBlocking {
        val id = aliceId()
        assertTrue(repo.setKeyDisabled("sg", id, true))

        // Server side: the fake server was told limit 0 (the whole
        // mechanism — there is no enable/disable endpoint).
        assertEquals(0L, fakeApi.keys[id]?.limitBytes)
        // Local side: disabled flag + remembered 400 GB plan limit.
        val key = entity(id)
        assertTrue(key.isDisabled)
        assertEquals(limit400Gb, key.previousLimitBytes)
        assertEquals(0L, key.dataLimitBytes)
        // The card still shows the remembered plan limit, not 0.
        val row = repo.toKeyRow(serverEntity, key)
        assertTrue(row.isDisabled)
        assertEquals(limit400Gb, row.dataLimitBytes)
        // Disabling is not a sale change: no sale row was recorded.
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun `enable restores the exact previous limit`() = runBlocking {
        val id = aliceId()
        assertTrue(repo.setKeyDisabled("sg", id, true))
        assertTrue(repo.setKeyDisabled("sg", id, false))

        assertEquals(limit400Gb, fakeApi.keys[id]?.limitBytes)
        val key = entity(id)
        assertFalse(key.isDisabled)
        assertNull(key.previousLimitBytes)
        assertEquals(limit400Gb, key.dataLimitBytes)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun `no-limit key round-trips with no limit`() = runBlocking {
        val id = bobId()
        assertTrue(repo.setKeyDisabled("sg", id, true))
        assertEquals(0L, fakeApi.keys[id]?.limitBytes)
        val disabled = entity(id)
        assertTrue(disabled.isDisabled)
        assertNull(disabled.previousLimitBytes)
        assertEquals(0L, disabled.dataLimitBytes)
        // The card shows "No GB limit" for a disabled no-limit key.
        assertNull(repo.toKeyRow(serverEntity, disabled).dataLimitBytes)

        assertTrue(repo.setKeyDisabled("sg", id, false))
        // Enable DELETEs the limit (it never had one) — no limit remains.
        assertNull(fakeApi.keys[id]?.limitBytes)
        val enabled = entity(id)
        assertFalse(enabled.isDisabled)
        assertNull(enabled.previousLimitBytes)
        assertNull(enabled.dataLimitBytes)
    }

    @Test
    fun `toggling twice returns to the original state`() = runBlocking {
        val id = aliceId()
        val before = entity(id)
        assertTrue(repo.setKeyDisabled("sg", id, true))
        assertTrue(repo.setKeyDisabled("sg", id, false))
        val after = entity(id)
        assertEquals(before.isDisabled, after.isDisabled)
        assertEquals(before.previousLimitBytes, after.previousLimitBytes)
        assertEquals(before.dataLimitBytes, after.dataLimitBytes)
        assertEquals(before.name, after.name)
        assertEquals(before.accessUrl, after.accessUrl)
        assertEquals(limit400Gb, fakeApi.keys[id]?.limitBytes)
    }

    @Test
    fun `refresh preserves disabled state`() = runBlocking {
        val id = aliceId()
        assertTrue(repo.setKeyDisabled("sg", id, true))
        // The server only knows limit 0 — a refresh must not silently
        // re-enable the key in the local cache.
        assertTrue(repo.refreshServer("sg").isSuccess)
        val key = entity(id)
        assertTrue(key.isDisabled)
        assertEquals(limit400Gb, key.previousLimitBytes)
        assertEquals(0L, key.dataLimitBytes)
    }

    @Test
    fun `disabled key status dot stays grey even when the store says used`() = runBlocking {
        val id = aliceId()
        assertTrue(repo.setKeyDisabled("sg", id, true))
        val disabled = entity(id)
        // A store that claims every key was recently used: the disabled
        // key must still read grey (never green), the enabled one green.
        val strictRepo = OutlineRepository(OutlineApi(), fakeDb, fakeStore, AlwaysUsedStore())
        assertFalse(strictRepo.toKeyRow(serverEntity, disabled).recentlyUsed)
        val enabled = entity(bobId())
        assertTrue(strictRepo.toKeyRow(serverEntity, enabled).recentlyUsed)
    }

    @Test
    fun `edit limit while disabled changes only the remembered limit`() = runBlocking {
        val id = aliceId()
        assertTrue(repo.setKeyDisabled("sg", id, true))
        // An Edit (or renewal) on a disabled key must not switch the
        // key back on: the server limit stays 0, the remembered limit
        // becomes the edited 1000 GB — and enable restores THAT.
        assertTrue(repo.setDataLimit("sg", id, 1000L))
        assertEquals(0L, fakeApi.keys[id]?.limitBytes)
        assertEquals(1_000_000_000_000L, entity(id).previousLimitBytes)
        assertTrue(repo.setKeyDisabled("sg", id, false))
        assertEquals(1_000_000_000_000L, fakeApi.keys[id]?.limitBytes)
    }

    @Test
    fun `flipping an already-flipped key is a no-op success`() = runBlocking {
        val id = aliceId()
        assertTrue(repo.setKeyDisabled("sg", id, false))
        assertEquals(limit400Gb, fakeApi.keys[id]?.limitBytes)
        assertFalse(entity(id).isDisabled)
    }

    // ---------- restore ----------

    private fun v2JsonForAlice(disabled: Boolean, withFields: Boolean): String {
        val keyJson = JSONObject().apply {
            put("name", "Alice")
            put("password", "pw-alice")
            put("dataLimitBytes", if (disabled) 0L else limit400Gb)
            put("isCredit", false)
            if (withFields) {
                if (disabled) put("isDisabled", true)
                if (disabled) put("previousLimitBytes", limit400Gb)
            }
        }
        return JSONObject().apply {
            put("version", 2)
            put(
                "servers",
                JSONArray().put(
                    JSONObject().apply {
                        put("name", "SG-FREE")
                        put("apiUrl", server.url("/SECRET").toString().trimEnd('/'))
                        put("trustSelfSigned", false)
                        put("keys", JSONArray().put(keyJson))
                    },
                ),
            )
        }.toString()
    }

    @Test
    fun `restore keeps disabled key disabled with its remembered limit`() = runBlocking {
        val id = aliceId()
        val report = repo.importSingleServerBackup(v2JsonForAlice(disabled = true, withFields = true), "sg")
        assertTrue(report != null)
        assertEquals(1, report!!.keysUpdated)
        assertEquals(0L, fakeApi.keys[id]?.limitBytes)
        val key = entity(id)
        assertTrue(key.isDisabled)
        assertEquals(limit400Gb, key.previousLimitBytes)
        assertEquals(0L, key.dataLimitBytes)
    }

    @Test
    fun `old-format backup restores as enabled`() = runBlocking {
        val id = aliceId()
        // Start disabled (server limit 0, flag set), then restore a
        // pre-v1.0.13 file: no disabled fields, limit 400 GB.
        assertTrue(repo.setKeyDisabled("sg", id, true))
        val report = repo.importSingleServerBackup(v2JsonForAlice(disabled = false, withFields = false), "sg")
        assertTrue(report != null)
        assertEquals(1, report!!.keysUpdated)
        assertEquals(limit400Gb, fakeApi.keys[id]?.limitBytes)
        val key = entity(id)
        assertFalse(key.isDisabled)
        assertNull(key.previousLimitBytes)
        assertEquals(limit400Gb, key.dataLimitBytes)
    }
}
