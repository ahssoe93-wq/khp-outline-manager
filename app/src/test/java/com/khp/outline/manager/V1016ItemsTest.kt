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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * v1.0.16 items:
 *
 * - (2) refresh audit — refreshServer hits exactly one server, createKey
 *   makes no extra network call (no full-server reload after a create).
 * - (3/9) Exp display-name logic — suffix shown when the toggle is ON,
 *   plain name when OFF.
 * - (4) pill slot order — TG before Credit before Moved-from before
 *   Disabled (the card packs only the visible pills, in this order).
 * - (10) server-tab equal-width rule — 2/3/4 pinned split the width,
 *   1 and 5+ do not.
 *
 * The repository tests reuse the fake-DAO + MockWebServer harness from
 * KeyDisableRepositoryTest: the fake server counts every request, so
 * "exactly one refresh for that server only" is asserted on the wire.
 */
class V1016ItemsTest {

    // ---------- tab equal-width rule (item 10) ----------

    @Test
    fun `2 3 and 4 pinned servers split the width equally`() {
        assertTrue(tabsUseEqualWidth(2))
        assertTrue(tabsUseEqualWidth(3))
        assertTrue(tabsUseEqualWidth(4))
    }

    @Test
    fun `1 pinned shows no tabs and 5 or more keep scrolling tabs`() {
        assertFalse(tabsUseEqualWidth(0))
        assertFalse(tabsUseEqualWidth(1))
        assertFalse(tabsUseEqualWidth(5))
        assertFalse(tabsUseEqualWidth(6))
    }

    // ---------- Exp display name (items 3 and 9) ----------

    /** A noon epoch — displayName shows its own date (no midnight -1 day). */
    private fun noonEpoch(day: Int, monthZeroBased: Int, year: Int): Long =
        Calendar.getInstance().apply {
            set(year, monthZeroBased, day, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `Exp ON shows the full _Exp_ suffix`() {
        assertEquals(
            "SawTar_Exp_10_2_2027",
            SsLink.displayName("SawTar", noonEpoch(10, Calendar.FEBRUARY, 2027), true),
        )
    }

    @Test
    fun `Exp OFF shows the plain name only`() {
        assertEquals(
            "SawTar",
            SsLink.displayName("SawTar", noonEpoch(10, Calendar.FEBRUARY, 2027), false),
        )
    }

    @Test
    fun `no expiry is the plain name in both toggle states`() {
        assertEquals("SawTar", SsLink.displayName("SawTar", null, true))
        assertEquals("SawTar", SsLink.displayName("SawTar", null, false))
    }

    @Test
    fun `the two-arg displayName still always shows the suffix (share links)`() {
        assertEquals(
            "SawTar_Exp_10_2_2027",
            SsLink.displayName("SawTar", noonEpoch(10, Calendar.FEBRUARY, 2027)),
        )
    }

    // ---------- pill slot order (item 4) ----------

    @Test
    fun `full pill set is TG Credit Moved-from Disabled in that order`() {
        assertEquals(
            listOf(
                KeyCardPill.TG,
                KeyCardPill.CREDIT,
                KeyCardPill.MOVED_FROM,
                KeyCardPill.DISABLED,
            ),
            keyCardPills(true, false, true, "JP-FREE", true),
        )
    }

    @Test
    fun `VB takes the TG slot, order otherwise unchanged`() {
        assertEquals(
            listOf(KeyCardPill.VB, KeyCardPill.CREDIT, KeyCardPill.MOVED_FROM),
            keyCardPills(false, true, true, "SG-FREE", false),
        )
    }

    @Test
    fun `TG plus OFF is just TG then Disabled - no placeholder slots in between`() {
        assertEquals(
            listOf(KeyCardPill.TG, KeyCardPill.DISABLED),
            keyCardPills(true, false, false, null, true),
        )
    }

    @Test
    fun `no pills at all is an empty list`() {
        assertEquals(
            emptyList<KeyCardPill>(),
            keyCardPills(false, false, false, null, false),
        )
    }

    // ---------- refresh audit (item 2): repo level ----------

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

    /** Fake Outline server — same shape as KeyDisableRepositoryTest. */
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

    private lateinit var serverA: MockWebServer
    private lateinit var serverB: MockWebServer
    private lateinit var fakeKeys: FakeKeyDao
    private lateinit var fakeSales: FakeSaleDao
    private lateinit var repo: OutlineRepository

    private val limit400Gb = 400_000_000_000L

    @Before
    fun setUp() {
        val apiA = FakeOutlineServer("SG-FREE")
        val apiB = FakeOutlineServer("JP-FREE")
        serverA = MockWebServer().apply { dispatcher = apiA; start() }
        serverB = MockWebServer().apply { dispatcher = apiB; start() }
        val servers = FakeServerDao()
        fakeKeys = FakeKeyDao()
        fakeSales = FakeSaleDao()
        val fakeDb = FakeAppDatabase(servers, fakeKeys, fakeSales)
        val fakeStore = FakeSecureStore(
            mapOf(
                "a" to serverA.url("/SECRET").toString().trimEnd('/'),
                "b" to serverB.url("/SECRET").toString().trimEnd('/'),
            ),
        )
        repo = OutlineRepository(OutlineApi(), fakeDb, fakeStore, InMemoryRecentUseStore())
        runBlocking {
            servers.upsert(
                ServerEntity(
                    id = "a", displayName = "SG-FREE", trustSelfSigned = false,
                    certSha256 = null, shareDomain = null, serverName = "SG-FREE", createdAt = 0L,
                ),
            )
            servers.upsert(
                ServerEntity(
                    id = "b", displayName = "JP-FREE", trustSelfSigned = false,
                    certSha256 = null, shareDomain = null, serverName = "JP-FREE", createdAt = 0L,
                ),
            )
            apiA.seed("Alice", "pw-alice", limit400Gb, 0L)
            apiB.seed("Bob", "pw-bob", null, 0L)
            assertTrue(repo.refreshServer("a").isSuccess)
            assertTrue(repo.refreshServer("b").isSuccess)
            // Drain the setUp requests so each test counts only its own.
            drain(serverA)
            drain(serverB)
        }
    }

    @After
    fun tearDown() {
        serverA.shutdown()
        serverB.shutdown()
    }

    /** Every recorded request so far, in order — "METHOD /path". */
    private fun drain(server: MockWebServer): List<String> {
        val out = mutableListOf<String>()
        while (true) {
            val req = server.takeRequest(200, TimeUnit.MILLISECONDS) ?: break
            out += "${req.method} ${(req.path ?: "").substringBefore('?')}"
        }
        return out
    }

    @Test
    fun `refreshServer hits exactly one server - one refresh, that server only`() = runBlocking {
        val beforeB = fakeKeys.getForServer("b").map { it.keyId to it.name }

        assertTrue(repo.refreshServer("a").isSuccess)

        // Server A: exactly one refresh = GET server + GET access-keys
        // + GET metrics/transfer, nothing else.
        assertEquals(
            listOf(
                "GET /SECRET/server",
                "GET /SECRET/access-keys",
                "GET /SECRET/metrics/transfer",
            ),
            drain(serverA),
        )
        // Server B: not a single request.
        assertEquals(emptyList<String>(), drain(serverB))
        // And B's cached keys are untouched.
        assertEquals(beforeB, fakeKeys.getForServer("b").map { it.keyId to it.name })
    }

    @Test
    fun `createKey makes no extra network call - POST plus limit only, no reload`() = runBlocking {
        val expiry = System.currentTimeMillis() + 30L * 24 * 60 * 60 * 1000

        val newId = repo.createKey(
            serverId = "a",
            gb = 400L,
            expiresAtEpochMs = expiry,
            isCredit = false,
            priceKs = 4000L,
            customName = "Carol",
            termMonths = 1,
        )
        assertNotNull(newId)

        // The whole create is POST access-keys + PUT data-limit.
        // Before v1.0.16 this was followed by a full refreshServer
        // (GET server + GET access-keys + GET metrics/transfer).
        val calls = drain(serverA)
        assertEquals("POST /SECRET/access-keys", calls[0])
        assertEquals("PUT /SECRET/access-keys/$newId/data-limit", calls[1])
        assertEquals(2, calls.size)

        // The created key still lands in the cache, with all meta —
        // the direct insert replaces the refresh, it does not skip it.
        val key = fakeKeys.getForServer("a").first { it.keyId == newId }
        assertEquals("Carol", key.name)
        assertEquals(limit400Gb, key.dataLimitBytes)
        assertEquals(0L, key.trafficBytes)
        assertEquals(expiry, key.expiresAtEpochMs)
        assertEquals(4000L, key.priceKs)
        assertNotNull(key.createdAtEpochMs)
        // And the paid sale was recorded.
        assertEquals(1, fakeSales.inserted.size)
        assertEquals(4000L, fakeSales.inserted[0].priceKs)
    }

    @Test
    fun `createKey without GB or price is a single POST and records no sale`() = runBlocking {
        val newId = repo.createKey(serverId = "a", customName = "Dave")
        assertNotNull(newId)

        assertEquals(listOf("POST /SECRET/access-keys"), drain(serverA))

        val key = fakeKeys.getForServer("a").first { it.keyId == newId }
        assertEquals("Dave", key.name)
        assertNull(key.dataLimitBytes)
        assertNull(key.priceKs)
        assertTrue(fakeSales.inserted.isEmpty())
    }
}
