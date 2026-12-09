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
import com.khp.outline.manager.repository.OutlineRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * v1.0.10: a paid credit sale carries its term. Root cause: the Paid
 * path called `recordSaleForKey` with no presets, so price/GB matching
 * failed and the expiry-minus-createdAt fallback found a null creation
 * time (keys restored from pre-v1.0.9 backups) — term null, no "3 M" in
 * rows and no months total in headers. The fix passes the user's
 * presets into `markKeyPaidAndRecordSale`, so price 10000 matches the
 * 3M preset.
 *
 * In-memory fake Room database (same shape as RestoreSalesTest); no
 * Outline server is hit — the Paid path only touches the local DB.
 */
class PaidTermTest {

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

    private val presets = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

    private class Fixture {
        /** Night 12:00 of 10 Jan 2027 (midnight ending that day). */
        private val expiresAt: Long = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2027)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val servers = FakeServerDao()
        val keys = FakeKeyDao()
        val sales = FakeSaleDao()
        val repo = OutlineRepository(
            OutlineApi(), FakeAppDatabase(servers, keys, sales), SecureStore(null),
        )

        init {
            runBlocking {
                servers.upsert(
                    ServerEntity(
                        id = "sg", displayName = "SG-FREE", trustSelfSigned = false,
                        certSha256 = null, shareDomain = null, serverName = "SG-FREE", createdAt = 0L,
                    ),
                )
            }
        }

        /**
         * Seed an unpaid credit key as restored from a pre-v1.0.9 backup:
         * NO creation time (null) — the old expiry-minus-createdAt
         * fallback could derive no term from it.
         */
        fun seedCreditKey(
            keyId: String = "k1",
            priceKs: Long? = 10_000L,
            limitBytes: Long? = 1_500_000_000_000L,
        ): String {
            runBlocking {
                keys.upsert(
                    KeyEntity(
                        serverId = "sg", keyId = keyId, name = "Saw-SG",
                        accessUrl = "ss://x", trafficBytes = 0L, dataLimitBytes = limitBytes,
                        expiresAtEpochMs = expiresAt, isCredit = true, priceKs = priceKs,
                        paidAtEpochMs = null, updatedAt = 0L, createdAtEpochMs = null,
                        dontCount = false, isTelegram = false, isViber = false,
                    ),
                )
            }
            return keyId
        }
    }

    @Test
    fun paidCreditSaleCarriesPresetTermFromPrice() {
        val f = Fixture()
        val keyId = f.seedCreditKey()

        val saleId = runBlocking { f.repo.markKeyPaidAndRecordSale("sg", keyId, presets) }
        assertNotNull(saleId)
        assertEquals(1, f.sales.inserted.size)
        val sale = f.sales.inserted.single()
        // 1500GB / 10000 Ks matches the 3M preset — the "3 M" the rows
        // and headers show.
        assertEquals(3, sale.termMonths)
        assertNull(sale.termDays)
        assertEquals(10_000L, sale.priceKs)
        assertTrue(sale.isCredit)
        assertNotNull(sale.paidAtEpochMs)
        // The sale lands on the PAYMENT day (same instant as paidAt).
        assertEquals(sale.paidAtEpochMs, sale.createdAtEpochMs)
        // The key itself is marked paid.
        val key = runBlocking { f.keys.getForServer("sg") }.single()
        assertNotNull(key.paidAtEpochMs)
    }

    @Test
    fun paidCreditSaleFallsBackToGbMatch() {
        val f = Fixture()
        // Custom price (no preset match) but a 1500GB limit.
        val keyId = f.seedCreditKey(priceKs = 25_000L)

        val saleId = runBlocking { f.repo.markKeyPaidAndRecordSale("sg", keyId, presets) }
        assertNotNull(saleId)
        assertEquals(3, f.sales.inserted.single().termMonths)
    }

    @Test
    fun paidCreditSaleWithoutPresetsHasNoTermWhenCreatedAtIsNull() {
        // Regression guard for the v1.0.10 root cause: with no presets
        // and no creation time, no term can be derived — this is why the
        // Paid path must be given the presets.
        val f = Fixture()
        val keyId = f.seedCreditKey()

        val saleId = runBlocking { f.repo.markKeyPaidAndRecordSale("sg", keyId) }
        assertNotNull(saleId)
        assertNull(f.sales.inserted.single().termMonths)
        assertNull(f.sales.inserted.single().termDays)
    }

    @Test
    fun payingTwiceRecordsOnlyOneSale() {
        val f = Fixture()
        val keyId = f.seedCreditKey()
        runBlocking { f.repo.markKeyPaidAndRecordSale("sg", keyId, presets) }

        val second = runBlocking { f.repo.markKeyPaidAndRecordSale("sg", keyId, presets) }
        assertNull(second)
        assertEquals(1, f.sales.inserted.size)
    }
}
