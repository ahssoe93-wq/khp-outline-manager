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
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.SalesTotals
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.UnpaidCreditKey
import com.khp.outline.manager.domain.salesToday
import com.khp.outline.manager.domain.summarizeSales
import com.khp.outline.manager.repository.OutlineRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * v1.0.14 — SALES TOTALS ALWAYS LIVE (user 2026-12-09 ~20:16).
 *
 * The totals the UI shows — header grand total, per-server subtotals,
 * monthly total, drawer subtitles — must update the moment the ledger
 * changes, on every open screen, with no manual refresh. The wiring
 * under test is exactly the wiring the app uses:
 *
 *   Room `sales` table --(SaleDao.observeAll, re-emits on every
 *   insert/delete/update)--> OutlineRepository.observeAllSales()
 *   --(MainViewModel.allSales, a StateFlow)--> every screen, which
 *   derives its totals with the real functions ([summarizeSales],
 *   [salesToday], [summarizeTodayCredit]) — the same derivation
 *   applied to the live flow here.
 *
 * A true MainViewModel instance cannot be built in this harness (no
 * Robolectric / Application — see the other repository tests, which
 * use the same fake-DAO + MockWebServer setup), so these tests drive
 * the repository through the real ledger operations and assert the
 * observed totals flow emits the new totals with NO load/refresh call
 * anywhere in the test — the flow itself is the proof.
 */
class V1014LiveTotalsTest {

    // ---------- live fakes (StateFlow-backed, like Room) ----------

    private class FakeServerDao : ServerDao {
        val rows = LinkedHashMap<String, ServerEntity>()
        override fun observeAll(): Flow<List<ServerEntity>> = flowOf(rows.values.toList())
        override suspend fun getById(id: String): ServerEntity? = rows[id]
        override suspend fun getAll(): List<ServerEntity> = rows.values.toList()
        override suspend fun upsert(server: ServerEntity) { rows[server.id] = server }
        override suspend fun delete(id: String) { rows.remove(id) }
    }

    private class FakeKeyDao : KeyDao {
        private val keysFlow = MutableStateFlow<List<KeyEntity>>(emptyList())
        private fun emit() { keysFlow.value = keysFlow.value.sortedBy { it.keyId } }
        override fun observeForServer(serverId: String): Flow<List<KeyEntity>> =
            keysFlow.map { list -> list.filter { it.serverId == serverId } }
        override suspend fun getForServer(serverId: String): List<KeyEntity> =
            keysFlow.value.filter { it.serverId == serverId }
        override fun observeAll(): Flow<List<KeyEntity>> = keysFlow
        override suspend fun getAll(): List<KeyEntity> = keysFlow.value
        override suspend fun upsertAll(keys: List<KeyEntity>) {
            keys.forEach { upsert(it) }
        }
        override suspend fun upsert(key: KeyEntity) {
            keysFlow.value = keysFlow.value.filterNot {
                it.serverId == key.serverId && it.keyId == key.keyId
            } + key
            emit()
        }
        override suspend fun deleteNotIn(serverId: String, keepIds: List<String>) {
            keysFlow.value = keysFlow.value.filterNot {
                it.serverId == serverId && it.keyId !in keepIds
            }
        }
        override suspend fun deleteForServer(serverId: String) {
            keysFlow.value = keysFlow.value.filterNot { it.serverId == serverId }
        }
        override suspend fun deleteKey(serverId: String, keyId: String) {
            keysFlow.value = keysFlow.value.filterNot {
                it.serverId == serverId && it.keyId == keyId
            }
        }
    }

    private class FakeSaleDao : SaleDao {
        private val salesFlow = MutableStateFlow<List<SaleRecord>>(emptyList())
        private var nextId = 1L
        override suspend fun insert(sale: SaleRecord): Long {
            val id = nextId++
            salesFlow.value = salesFlow.value + sale.copy(id = id)
            return id
        }
        override fun observeAll(): Flow<List<SaleRecord>> = salesFlow
        override suspend fun updateDontCountForKey(serverId: String, keyId: String, dontCount: Boolean) {
            salesFlow.value = salesFlow.value.map { sale ->
                if (sale.serverId == serverId && sale.keyId == keyId) sale.copy(dontCount = dontCount)
                else sale
            }
        }
        override suspend fun getForDay(serverId: String, dayStartMs: Long, dayEndMs: Long): List<SaleRecord> =
            salesFlow.value.filter { it.serverId == serverId && it.createdAtEpochMs in dayStartMs until dayEndMs }
        override suspend fun getDays(): List<Long> = emptyList()
        override suspend fun getDaysForServer(serverId: String): List<Long> = emptyList()
        override suspend fun deleteForKey(serverId: String, keyId: String) {
            salesFlow.value = salesFlow.value.filterNot {
                it.serverId == serverId && it.keyId == keyId
            }
        }
        override suspend fun getAll(): List<SaleRecord> = salesFlow.value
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

    // ---------- fake Outline server (same dispatcher shape as MoveKeyRepositoryTest) ----------

    private class FakeOutlineServer(private val displayName: String) : Dispatcher() {
        data class FakeKey(val id: String, var name: String, var password: String, var limitBytes: Long?)
        val keys = LinkedHashMap<String, FakeKey>()
        val traffic = mutableMapOf<String, Long>()
        private var nextId = 100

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

    private val presets = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

    private lateinit var sgServer: MockWebServer
    private lateinit var jpServer: MockWebServer
    private lateinit var fakeKeys: FakeKeyDao
    private lateinit var fakeSales: FakeSaleDao
    private lateinit var repo: OutlineRepository

    @Before
    fun setUp() {
        sgServer = MockWebServer().apply { dispatcher = FakeOutlineServer("SG-FREE"); start() }
        jpServer = MockWebServer().apply { dispatcher = FakeOutlineServer("JP-FREE"); start() }
        val servers = FakeServerDao()
        fakeKeys = FakeKeyDao()
        fakeSales = FakeSaleDao()
        val db = FakeAppDatabase(servers, fakeKeys, fakeSales)
        val urls = mapOf(
            "sg" to sgServer.url("/SECRET").toString().trimEnd('/'),
            "jp" to jpServer.url("/SECRET").toString().trimEnd('/'),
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
        sgServer.shutdown()
        jpServer.shutdown()
    }

    // ---------- live observation (the UI's derivation, on the live flow) ----------

    /**
     * The totals the drawer / Daily Sales screen / dialogs show: today's
     * sales across all servers, derived with the real functions from
     * every ledger emission. Collecting this is what the UI does via
     * MainViewModel.allSales + remember(allSales) { summarizeSales(...) }.
     */
    private class LiveTotals {
        val salesSeen = mutableListOf<List<SaleRecord>>()
        val totalsSeen = mutableListOf<SalesTotals>()
        val creditSeen = mutableListOf<SalesTotals>()
    }

    private suspend fun kotlinx.coroutines.CoroutineScope.collectLive(
        repo: OutlineRepository,
        live: LiveTotals,
        block: suspend () -> Unit,
    ) {
        val salesJob = launch {
            repo.observeAllSales().collect { sales ->
                live.salesSeen += sales
                live.totalsSeen += summarizeSales(salesToday(sales))
            }
        }
        val creditJob = launch {
            repo.observeAllKeys().collect { keys ->
                val unpaid = keys.filter { it.isCredit && it.paidAtEpochMs == null }.map {
                    UnpaidCreditKey(
                        it.serverId, it.keyId, it.name, it.createdAtEpochMs,
                        it.dataLimitBytes, it.expiresAtEpochMs, it.priceKs,
                    )
                }
                live.creditSeen += summarizeTodayCredit(unpaid, presets)
            }
        }
        try {
            block()
        } finally {
            salesJob.cancel()
            creditJob.cancel()
        }
    }

    /** Poll until [check] holds (the collector runs on another thread). */
    private suspend fun awaitTotals(timeoutMs: Long = 5_000, what: String, check: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!check()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("timed out waiting for live totals: $what")
            }
            delay(25)
        }
    }

    private suspend fun createPaidKey(
        serverId: String = "sg",
        name: String = "AungZin",
        gb: Long = 400,
        priceKs: Long = 4_000,
        termMonths: Int = 2,
        isCredit: Boolean = false,
    ): String {
        val id = repo.createKey(
            serverId = serverId, gb = gb, priceKs = priceKs,
            customName = name, termMonths = termMonths, isCredit = isCredit,
        )
        assertNotNull("createKey should succeed", id)
        return id!!
    }

    // ---------- tests ----------

    @Test
    fun createKeyIncreasesLiveTotalsAtOnce() = runBlocking {
        val live = LiveTotals()
        collectLive(repo, live) {
            awaitTotals(what = "initial zero totals") {
                live.totalsSeen.lastOrNull() == SalesTotals(0, 0, 0, 0)
            }
            createPaidKey(name = "AungZin", gb = 400, priceKs = 4_000, termMonths = 2)
            // No load/refresh call anywhere: the flow itself must emit.
            awaitTotals(what = "totals after create") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 2, 0, 4_000)
            }
            val lastSales = live.salesSeen.last()
            assertEquals(1, lastSales.size)
            assertEquals("sg", lastSales[0].serverId)
            assertEquals("AungZin", lastSales[0].keyName)
        }
    }

    @Test
    fun payCreditKeyMovesTotalsAtOnce() = runBlocking {
        val live = LiveTotals()
        collectLive(repo, live) {
            awaitTotals(what = "initial zero totals") {
                live.totalsSeen.lastOrNull() == SalesTotals(0, 0, 0, 0)
            }
            val id = createPaidKey(
                name = "MOE", gb = 1_000, priceKs = 10_000, termMonths = 3, isCredit = true,
            )
            // A credit key is no sale yet — but the credit total shows it.
            awaitTotals(what = "credit total after credit create") {
                live.creditSeen.lastOrNull() == SalesTotals(1, 3, 0, 10_000)
            }
            assertEquals(SalesTotals(0, 0, 0, 0), live.totalsSeen.last())
            repo.markKeyPaidAndRecordSale("sg", id, presets)
            // Sales up AND credit down, at once, no refresh.
            awaitTotals(what = "sales total after Paid") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 3, 0, 10_000)
            }
            awaitTotals(what = "credit total after Paid") {
                live.creditSeen.lastOrNull() == SalesTotals(0, 0, 0, 0)
            }
        }
    }

    @Test
    fun deleteKeyDecreasesLiveTotalsAtOnce() = runBlocking {
        val live = LiveTotals()
        collectLive(repo, live) {
            val id = createPaidKey(name = "Goe", gb = 400, priceKs = 7_000, termMonths = 2)
            awaitTotals(what = "totals after create") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 2, 0, 7_000)
            }
            assertTrue(repo.deleteKey("sg", id))
            // The sale is undone with the key: totals drop at once.
            awaitTotals(what = "totals after delete") {
                live.totalsSeen.lastOrNull() == SalesTotals(0, 0, 0, 0)
            }
            assertTrue(repo.getAllSales().isEmpty())
        }
    }

    @Test
    fun dontCountToggleRemovesFromTotalsAtOnce() = runBlocking {
        val live = LiveTotals()
        collectLive(repo, live) {
            val id = createPaidKey(name = "HlaYe", gb = 400, priceKs = 7_000, termMonths = 2)
            awaitTotals(what = "totals after create") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 2, 0, 7_000)
            }
            repo.updateKeyFlags("sg", id, dontCount = true, isTelegram = false, isViber = false)
            awaitTotals(what = "totals after Don't-count on") {
                live.totalsSeen.lastOrNull() == SalesTotals(0, 0, 0, 0)
            }
            // The sale row stays in the ledger — only its flag flipped.
            assertEquals(1, repo.getAllSales().size)
            assertTrue(repo.getAllSales()[0].dontCount)
            // Untoggling brings the sale straight back.
            repo.updateKeyFlags("sg", id, dontCount = false, isTelegram = false, isViber = false)
            awaitTotals(what = "totals after Don't-count off") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 2, 0, 7_000)
            }
        }
    }

    @Test
    fun moveKeyKeepsGrandTotal() = runBlocking {
        val live = LiveTotals()
        collectLive(repo, live) {
            val id = createPaidKey(name = "HeinThuAung", gb = 1_500, priceKs = 10_000, termMonths = 3)
            awaitTotals(what = "totals after create") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 3, 0, 10_000)
            }
            val result = repo.moveKey("sg", id, "jp")
            assertTrue(result is OutlineRepository.MoveResult.Success)
            // A move is never a sale: one sale row, same grand total.
            awaitTotals(what = "totals still one sale after move") {
                live.totalsSeen.lastOrNull() == SalesTotals(1, 3, 0, 10_000)
            }
            assertEquals(1, repo.getAllSales().size)
            assertEquals(1, fakeKeys.getForServer("jp").size)
            assertTrue(fakeKeys.getForServer("sg").isEmpty())
        }
    }
}
