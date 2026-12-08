package com.khp.outline.manager

import androidx.room.InvalidationTracker
import androidx.room.RoomOpenDelegateMarker
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.KeyDao
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SaleDao
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.SecureStore
import com.khp.outline.manager.data.ServerDao
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.ServerCreateResult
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

/**
 * v1.0.8: create one key on SG+JP+TH at once, at the repository level,
 * against three MockWebServer Outline servers with an in-memory fake Room
 * database. No real server, no Android framework beyond the MockContext
 * stub the fake SecureStore needs for its constructor.
 *
 * The harness mirrors [MoveKeyRepositoryTest]'s fakes (kept separate so
 * Feature 1's test file stays untouched).
 *
 * The sale ledger is the fake SaleDao's insert log: one sale per created
 * key when it counts as a sale, none for a server that already had the
 * key, none for credit / Don't-count keys.
 */
class MultiCreateRepositoryTest {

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
    }

    private class FakeAppDatabase(
        private val servers: ServerDao,
        private val keys: KeyDao,
        private val sales: SaleDao,
    ) : AppDatabase() {
        override fun serverDao(): ServerDao = servers
        override fun keyDao(): KeyDao = keys
        override fun saleDao(): SaleDao = sales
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
                    if (failCreate) return MockResponse().setResponseCode(500)
                    val body = JSONObject(request.body.readUtf8())
                    val name = body.optString("name", "")
                    val key = FakeKey((nextId++).toString(), name, "generated-$nextId", null)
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

    private lateinit var sgServer: MockWebServer
    private lateinit var jpServer: MockWebServer
    private lateinit var thServer: MockWebServer
    private lateinit var sgApi: FakeOutlineServer
    private lateinit var jpApi: FakeOutlineServer
    private lateinit var thApi: FakeOutlineServer
    private lateinit var fakeKeys: FakeKeyDao
    private lateinit var fakeSales: FakeSaleDao
    private lateinit var repo: OutlineRepository

    @Before
    fun setUp() {
        sgApi = FakeOutlineServer("SG-FREE")
        jpApi = FakeOutlineServer("JP-FREE")
        thApi = FakeOutlineServer("TH-XI")
        sgServer = MockWebServer().apply { dispatcher = sgApi; start() }
        jpServer = MockWebServer().apply { dispatcher = jpApi; start() }
        thServer = MockWebServer().apply { dispatcher = thApi; start() }
        val servers = FakeServerDao()
        fakeKeys = FakeKeyDao()
        fakeSales = FakeSaleDao()
        val db = FakeAppDatabase(servers, fakeKeys, fakeSales)
        val urls = mapOf(
            "sg" to sgServer.url("/SECRET").toString().trimEnd('/'),
            "jp" to jpServer.url("/SECRET").toString().trimEnd('/'),
            "th" to thServer.url("/SECRET").toString().trimEnd('/'),
        )
        repo = OutlineRepository(OutlineApi(), db, FakeSecureStore(urls))
        runBlocking {
            listOf(
                "sg" to "SG-FREE",
                "jp" to "JP-FREE",
                "th" to "TH-XI",
            ).forEach { (id, displayName) ->
                servers.upsert(
                    ServerEntity(
                        id = id, displayName = displayName, trustSelfSigned = false,
                        certSha256 = null, shareDomain = null, serverName = displayName, createdAt = 0L,
                    ),
                )
            }
        }
    }

    @After
    fun tearDown() {
        sgServer.shutdown()
        jpServer.shutdown()
        thServer.shutdown()
    }

    private fun createThree(
        gb: Long? = 400L,
        priceKs: Long? = 4_000L,
        isCredit: Boolean = false,
        dontCount: Boolean = false,
        serverIds: List<String> = listOf("sg", "jp", "th"),
    ): List<ServerCreateResult> = runBlocking {
        repo.createKeyOnServers(
            serverIds = serverIds,
            gb = gb,
            expiresAtEpochMs = expiresAt,
            isCredit = isCredit,
            priceKs = priceKs,
            baseName = "KHP-VPN2",
            termMonths = 1,
            dontCount = dontCount,
            isTelegram = false,
            isViber = false,
        )
    }

    private fun keysOn(serverId: String): List<KeyEntity> = runBlocking { fakeKeys.getForServer(serverId) }

    // ---------- tests ----------

    @Test
    fun createsOnAllThreeServersWithSuffixedNamesSameGbExpiryAndOneSaleEach() {
        val results = createThree()

        assertEquals(3, results.size)
        assertTrue(results.all { it is ServerCreateResult.Created })
        assertEquals(listOf("sg", "jp", "th"), results.map { it.serverId })

        // Suffixed names on the servers, same 400 GB limit everywhere.
        assertEquals("KHP-VPN2-SG", sgApi.keys.values.single().name)
        assertEquals("KHP-VPN2-JP", jpApi.keys.values.single().name)
        assertEquals("KHP-VPN2-TH", thApi.keys.values.single().name)
        assertEquals(400_000_000_000L, sgApi.keys.values.single().limitBytes)
        assertEquals(400_000_000_000L, jpApi.keys.values.single().limitBytes)
        assertEquals(400_000_000_000L, thApi.keys.values.single().limitBytes)

        // Same expiry + price in the local cache on every server.
        listOf("sg", "jp", "th").forEach { serverId ->
            val row = keysOn(serverId).single()
            assertEquals(expiresAt, row.expiresAtEpochMs)
            assertEquals(4_000L, row.priceKs)
            assertEquals(false, row.isCredit)
            assertTrue(row.createdAtEpochMs != null)
        }

        // One sale per server (the existing per-server today-only rule).
        assertEquals(3, fakeSales.inserted.size)
        assertEquals(listOf("jp", "sg", "th"), fakeSales.inserted.map { it.serverId }.sorted())
        assertTrue(fakeSales.inserted.all { it.priceKs == 4_000L && it.termMonths == 1 })
    }

    @Test
    fun alreadyCreatedServerIsSkippedNotDuplicatedAndRecordsNoSale() {
        // JP already has a key with the suffixed name (mock + cache).
        val existing = jpApi.seed("KHP-VPN2-JP", "pw-jp-1", 400_000_000_000L, 0L)
        runBlocking {
            fakeKeys.upsert(
                KeyEntity(
                    serverId = "jp", keyId = existing.id, name = "KHP-VPN2-JP",
                    accessUrl = jpApi.accessUrl(existing),
                    trafficBytes = 0L, dataLimitBytes = 400_000_000_000L,
                    expiresAtEpochMs = expiresAt, isCredit = false, priceKs = 4_000L,
                    paidAtEpochMs = null, updatedAt = 0L, createdAtEpochMs = 0L,
                    dontCount = false, isTelegram = false, isViber = false,
                ),
            )
        }

        val results = createThree()

        assertTrue(results[0] is ServerCreateResult.Created)
        assertEquals("sg", results[0].serverId)
        assertEquals(ServerCreateResult.AlreadyCreated("jp", existing.id), results[1])
        assertTrue(results[2] is ServerCreateResult.Created)
        assertEquals("th", results[2].serverId)

        // JP still has exactly one key, the original — never duplicated.
        assertEquals(1, jpApi.keys.size)
        assertEquals("pw-jp-1", jpApi.keys.values.single().password)
        assertEquals(1, keysOn("jp").size)

        // Only SG + TH recorded a sale; the skipped server recorded none.
        assertEquals(2, fakeSales.inserted.size)
        assertEquals(listOf("sg", "th"), fakeSales.inserted.map { it.serverId }.sorted())
    }

    @Test
    fun oneServerFailureDoesNotStopTheOthers() {
        thApi.failCreate = true

        val results = createThree()

        assertTrue(results[0] is ServerCreateResult.Created)
        assertTrue(results[1] is ServerCreateResult.Created)
        assertEquals(ServerCreateResult.Failed("th"), results[2])
        assertEquals(1, sgApi.keys.size)
        assertEquals(1, jpApi.keys.size)
        assertTrue(thApi.keys.isEmpty())
        assertEquals(2, fakeSales.inserted.size)
    }

    @Test
    fun allServersFailingReportsAllFailed() {
        sgApi.failCreate = true
        jpApi.failCreate = true
        thApi.failCreate = true

        val results = createThree()

        assertEquals(
            listOf(
                ServerCreateResult.Failed("sg"),
                ServerCreateResult.Failed("jp"),
                ServerCreateResult.Failed("th"),
            ),
            results,
        )
        assertTrue(sgApi.keys.isEmpty() && jpApi.keys.isEmpty() && thApi.keys.isEmpty())
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun retryRunsOnlyFailedServersAndNeverDuplicates() {
        thApi.failCreate = true
        val first = createThree()
        assertEquals(ServerCreateResult.Failed("th"), first[2])

        // TH is fixed; retry ONLY the failed server.
        thApi.failCreate = false
        val retry = runBlocking {
            repo.createKeyOnServers(
                serverIds = listOf("th"),
                gb = 400L,
                expiresAtEpochMs = expiresAt,
                isCredit = false,
                priceKs = 4_000L,
                baseName = "KHP-VPN2",
                termMonths = 1,
                dontCount = false,
                isTelegram = false,
                isViber = false,
            )
        }
        assertEquals(1, retry.size)
        assertTrue(retry[0] is ServerCreateResult.Created)

        // SG/JP were never re-created; TH has exactly one key now.
        assertEquals(1, sgApi.keys.size)
        assertEquals(1, jpApi.keys.size)
        assertEquals(1, thApi.keys.size)
        assertEquals("KHP-VPN2-TH", thApi.keys.values.single().name)
        assertEquals(3, fakeSales.inserted.size)

        // A second full attempt finds every server already has the key —
        // nothing is created again, no extra sale is recorded.
        val second = createThree()
        assertTrue(second.all { it is ServerCreateResult.AlreadyCreated })
        assertEquals(1, sgApi.keys.size)
        assertEquals(1, jpApi.keys.size)
        assertEquals(1, thApi.keys.size)
        assertEquals(3, fakeSales.inserted.size)
    }

    @Test
    fun creditKeyRecordsNoSaleOnAnyServer() {
        val results = createThree(isCredit = true)
        assertTrue(results.all { it is ServerCreateResult.Created })
        assertEquals(3, sgApi.keys.size + jpApi.keys.size + thApi.keys.size)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun dontCountRecordsNoSale() {
        val results = createThree(dontCount = true)
        assertTrue(results.all { it is ServerCreateResult.Created })
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun singleServerCreateIsOneCreate() {
        // The single-server path (one server in the app / one ticked):
        // exactly one create, one key, one sale — unchanged behaviour.
        val results = createThree(serverIds = listOf("sg"))
        assertEquals(1, results.size)
        assertTrue(results[0] is ServerCreateResult.Created)
        assertEquals("KHP-VPN2-SG", sgApi.keys.values.single().name)
        assertTrue(jpApi.keys.isEmpty() && thApi.keys.isEmpty())
        assertEquals(1, fakeSales.inserted.size)
        assertEquals("sg", fakeSales.inserted.single().serverId)
    }

    @Test
    fun unknownServerIdReportsFailed() {
        val results = createThree(serverIds = listOf("nope"))
        assertEquals(listOf(ServerCreateResult.Failed("nope")), results)
        assertTrue(fakeSales.inserted.isEmpty())
    }

    @Test
    fun duplicateServerIdsAreCreatedOnce() {
        val results = createThree(serverIds = listOf("sg", "sg", "jp"))
        assertEquals(2, results.size)
        assertEquals(listOf("sg", "jp"), results.map { it.serverId })
        assertEquals(1, sgApi.keys.size)
        assertEquals(1, jpApi.keys.size)
        assertEquals(2, fakeSales.inserted.size)
    }
}
