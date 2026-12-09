package com.khp.outline.manager

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegateMarker
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.UsageSampleDao
import com.khp.outline.manager.data.UsageSampleEntity
import com.khp.outline.manager.data.BackupCodec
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

/**
 * v1.0.9: the sales ledger + key creation time / flags survive a
 * backup -> wipe -> restore round-trip, against one MockWebServer
 * Outline server with an in-memory fake Room database. Same fake-API
 * pattern as MoveKeyRepositoryTest.
 *
 * Restoring the same file twice must never double-count a sale, and an
 * old-format v2 file (no sales array, no new key fields) must restore
 * exactly as before — existing sales and key meta untouched.
 */
class RestoreSalesTest {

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

    // ---------- fake Outline server (MockWebServer dispatcher) ----------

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

    private lateinit var mockServer: MockWebServer
    private lateinit var mockApi: FakeOutlineServer
    private lateinit var fakeKeys: FakeKeyDao
    private lateinit var fakeSales: FakeSaleDao
    private lateinit var repo: OutlineRepository

    @Before
    fun setUp() {
        mockApi = FakeOutlineServer("SG-FREE")
        mockServer = MockWebServer().apply { dispatcher = mockApi; start() }
        val servers = FakeServerDao()
        fakeKeys = FakeKeyDao()
        fakeSales = FakeSaleDao()
        val db = FakeAppDatabase(servers, fakeKeys, fakeSales)
        val urls = mapOf(
            "sg" to mockServer.url("/SECRET").toString().trimEnd('/'),
        )
        repo = OutlineRepository(OutlineApi(), db, FakeSecureStore(urls))
        runBlocking {
            servers.upsert(
                ServerEntity(
                    id = "sg", displayName = "SG-FREE", trustSelfSigned = false,
                    certSha256 = null, shareDomain = null, serverName = "SG-FREE", createdAt = 0L,
                ),
            )
        }
    }

    @After
    fun tearDown() {
        mockServer.shutdown()
    }

    /** Seed one key on the mock AND in the local cache, with full meta. */
    private fun seedKey(
        name: String = "Aung",
        password: String = "pw-aung-1",
        limitBytes: Long? = 400_000_000_000L,
    ): String {
        val mock = mockApi.seed(name, password, limitBytes, 100_000_000_000L)
        runBlocking {
            fakeKeys.upsert(
                KeyEntity(
                    serverId = "sg", keyId = mock.id, name = name,
                    accessUrl = mockApi.accessUrl(mock),
                    trafficBytes = 100_000_000_000L, dataLimitBytes = limitBytes,
                    expiresAtEpochMs = expiresAt, isCredit = false, priceKs = 4_000L,
                    paidAtEpochMs = null, updatedAt = 0L, createdAtEpochMs = createdAt,
                    dontCount = true, isTelegram = true, isViber = false,
                ),
            )
        }
        return mock.id
    }

    private fun seedSales(keyId: String) {
        runBlocking {
            // A sale for the live key…
            fakeSales.insert(
                SaleRecord(
                    serverId = "sg", serverName = "SG-FREE", keyId = keyId, keyName = "Aung",
                    createdAtEpochMs = createdAt, termMonths = 1, termDays = null,
                    priceKs = 4_000L, isCredit = false, paidAtEpochMs = null, dontCount = true,
                ),
            )
            // …and a sale for a key that no longer exists (deleted key's
            // history must survive too — sales are history, not key rows).
            fakeSales.insert(
                SaleRecord(
                    serverId = "sg", serverName = "SG-FREE", keyId = "999", keyName = "Gone",
                    createdAtEpochMs = createdAt - 86_400_000L, termMonths = 2, termDays = null,
                    priceKs = 7_000L, isCredit = true, paidAtEpochMs = createdAt - 86_400_000L,
                    dontCount = false,
                ),
            )
        }
    }

    // ---------- tests ----------

    @Test
    fun backupWipeRestoreKeepsSalesCreatedAtAndFlags() {
        val keyId = seedKey()
        seedSales(keyId)

        // Build the backup through the repository, then through real JSON.
        val (servers, skipped) = runBlocking { repo.buildFullBackup() }
        assertEquals(0, skipped)
        assertEquals(1, servers.size)
        assertEquals(2, servers[0].sales.size)
        assertEquals(createdAt, servers[0].keys[0].createdAtEpochMs)
        assertTrue(servers[0].keys[0].dontCount)
        assertTrue(servers[0].keys[0].isTelegram)
        val json = BackupCodec.exportFull(servers)
        val file = BackupCodec.import(json) as BackupCodec.BackupFile.V2

        // Wipe: the server lost the key, the phone lost keys + sales.
        mockApi.keys.clear()
        runBlocking {
            fakeKeys.deleteForServer("sg")
            fakeSales.inserted.clear()
        }
        assertTrue(runBlocking { fakeSales.getAll() }.isEmpty())

        // Restore.
        val report = runBlocking { repo.restoreFullBackup(file.servers) }
        assertEquals(1, report.serversRestored)
        assertEquals(1, report.keysCreated)
        assertEquals(0, report.keysUpdated)
        assertEquals(0, report.keysSkipped)
        assertEquals(0, report.failedServers)
        assertEquals(0, report.failedKeys)

        // The key is back on the server with the SAME password + limit.
        assertEquals(1, mockApi.keys.size)
        val mockKey = mockApi.keys.values.single()
        assertEquals("Aung", mockKey.name)
        assertEquals("pw-aung-1", mockKey.password)
        assertEquals(400_000_000_000L, mockKey.limitBytes)

        // The restored key row carries its creation time + flags.
        val restored = runBlocking { fakeKeys.getForServer("sg") }.single()
        assertEquals(expiresAt, restored.expiresAtEpochMs)
        assertEquals(createdAt, restored.createdAtEpochMs)
        assertTrue(restored.dontCount)
        assertTrue(restored.isTelegram)
        assertFalse(restored.isViber)
        assertEquals(4_000L, restored.priceKs)

        // Both sales are back, with their fields intact.
        val sales = runBlocking { fakeSales.getAll() }
        assertEquals(2, sales.size)
        val aungSale = sales.single { it.keyId == keyId }
        assertEquals("Aung", aungSale.keyName)
        assertEquals(createdAt, aungSale.createdAtEpochMs)
        assertEquals(1, aungSale.termMonths)
        assertEquals(4_000L, aungSale.priceKs)
        assertTrue(aungSale.dontCount)
        val goneSale = sales.single { it.keyId == "999" }
        assertEquals("Gone", goneSale.keyName)
        assertEquals(2, goneSale.termMonths)
        assertEquals(7_000L, goneSale.priceKs)
        assertTrue(goneSale.isCredit)

        // Restoring the SAME file again must not double-count anything.
        val second = runBlocking { repo.restoreFullBackup(file.servers) }
        assertEquals(1, second.serversRestored)
        assertEquals(0, second.keysCreated)
        assertEquals(1, second.keysSkipped)
        assertEquals(1, mockApi.keys.size)
        assertEquals(1, runBlocking { fakeKeys.getForServer("sg") }.size)
        assertEquals(2, runBlocking { fakeSales.getAll() }.size)
    }

    @Test
    fun oldFormatRestoreKeepsExistingSalesAndKeyMeta() {
        val keyId = seedKey()
        seedSales(keyId)

        // A v2 file written before v1.0.9: no "sales" array, no createdAt /
        // dontCount / isTelegram / isViber on the key. Same server URL, so
        // the restore matches the existing server (key -> Skip path).
        val apiUrl = mockServer.url("/SECRET").toString().trimEnd('/')
        val json = """{"version":2,"servers":[{"name":"SG-FREE","apiUrl":"$apiUrl","trustSelfSigned":false,"keys":[
            {"name":"Aung","password":"pw-aung-1","dataLimitBytes":400000000000,"expiresAtEpochMs":$expiresAt,"isCredit":false,"priceKs":4000}
        ]}]}"""
        val file = BackupCodec.import(json) as BackupCodec.BackupFile.V2
        assertTrue(file.servers[0].sales.isEmpty())
        assertNull(file.servers[0].keys[0].createdAtEpochMs)

        val report = runBlocking { repo.restoreFullBackup(file.servers) }
        assertEquals(1, report.serversRestored)
        assertEquals(1, report.keysSkipped)

        // The key's creation time + flags survive (the old file must not
        // wipe what it never carried), and the sales ledger is untouched.
        val key = runBlocking { fakeKeys.getForServer("sg") }.single()
        assertEquals(createdAt, key.createdAtEpochMs)
        assertTrue(key.dontCount)
        assertTrue(key.isTelegram)
        assertFalse(key.isViber)
        assertEquals(2, runBlocking { fakeSales.getAll() }.size)
    }
}
