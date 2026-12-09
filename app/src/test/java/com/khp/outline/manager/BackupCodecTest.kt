package com.khp.outline.manager

import com.khp.outline.manager.data.BackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.3 full backup (v2): round-trip, v1 import still works, junk rejected. */
class BackupCodecTest {

    private fun v2Server() = BackupCodec.FullBackupServer(
        name = "Test",
        apiUrl = "https://1.2.3.4:8443/SECRET",
        trustSelfSigned = true,
        certSha256 = null,
        shareDomain = "test.example.com",
        keys = listOf(
            BackupCodec.FullBackupKey(
                name = "Alice",
                password = "pw-alice-1",
                dataLimitBytes = 400_000_000_000L,
                expiresAtEpochMs = 1_800_000_000_000L,
                isCredit = true,
                priceKs = 4_000L,
                paidAtEpochMs = null,
            ),
            BackupCodec.FullBackupKey(
                name = "Key 1",
                password = "pw-key-1",
                dataLimitBytes = null,
                expiresAtEpochMs = null,
                isCredit = false,
                priceKs = null,
                paidAtEpochMs = null,
            ),
        ),
    )

    @Test
    fun v2RoundTripPreservesPasswordsAndMeta() {
        val servers = listOf(v2Server())
        val parsed = BackupCodec.import(BackupCodec.exportFull(servers))
        assertTrue(parsed is BackupCodec.BackupFile.V2)
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(servers, v2.servers)
    }

    @Test
    fun v2SkipsKeysWithoutPasswordOnImport() {
        val json = """{"version":2,"servers":[{"name":"S","apiUrl":"https://1.2.3.4:8443/X","trustSelfSigned":true,"keys":[
            {"name":"Good","password":"pw-1"},
            {"name":"Bad","password":""},
            {"name":"AlsoBad"}
        ]}]}"""
        val parsed = BackupCodec.import(json)
        assertTrue(parsed is BackupCodec.BackupFile.V2)
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(1, v2.servers[0].keys.size)
        assertEquals("Good", v2.servers[0].keys[0].name)
    }

    @Test
    fun v1ImportStillWorks() {
        val json = """{"version":1,"servers":[{"name":"Old","apiUrl":"https://1.2.3.4:8443/X","trustSelfSigned":false,"keys":[{"id":"0","expiresAtEpochMs":123}]}]}"""
        val parsed = BackupCodec.import(json)
        assertTrue(parsed is BackupCodec.BackupFile.V1)
        val v1 = parsed as BackupCodec.BackupFile.V1
        assertEquals(1, v1.servers.size)
        assertEquals(123L, v1.servers[0].keyExpiries["0"])
    }

    @Test
    fun junkIsRejected() {
        assertNull(BackupCodec.import("hello"))
        assertNull(BackupCodec.import("{}"))
        assertNull(BackupCodec.import("""{"version":99,"servers":[]}"""))
    }

    // ---------- v1.0.7: per-server export ----------

    @Test
    fun exportSingleServerHasExactlyOneServer() {
        val json = BackupCodec.exportSingleServer(v2Server())
        val parsed = BackupCodec.import(json)
        assertTrue(parsed is BackupCodec.BackupFile.V2)
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(1, v2.servers.size)
        assertEquals(listOf(v2Server()), v2.servers)
    }

    @Test
    fun exportSingleServerKeepsAllMetaFields() {
        // expiresAtEpochMs / isCredit / priceKs / paidAtEpochMs survive the
        // one-server round-trip — the auto-backup file must restore them.
        val server = BackupCodec.FullBackupServer(
            name = "SG-FREE",
            apiUrl = "https://1.2.3.4:8443/S",
            trustSelfSigned = true,
            certSha256 = null,
            shareDomain = null,
            keys = listOf(
                BackupCodec.FullBackupKey(
                    name = "Alice",
                    password = "pw-1",
                    dataLimitBytes = 400_000_000_000L,
                    expiresAtEpochMs = 1_800_000_000_000L,
                    isCredit = true,
                    priceKs = 4_000L,
                    paidAtEpochMs = 1_799_000_000_000L,
                ),
            ),
        )
        val parsed = BackupCodec.import(BackupCodec.exportSingleServer(server))
        val key = (parsed as BackupCodec.BackupFile.V2).servers[0].keys[0]
        assertEquals(1_800_000_000_000L, key.expiresAtEpochMs)
        assertTrue(key.isCredit)
        assertEquals(4_000L, key.priceKs)
        assertEquals(1_799_000_000_000L, key.paidAtEpochMs)
    }

    @Test
    fun exportSingleServerEmptyServerEdgeCase() {
        val server = BackupCodec.FullBackupServer(
            name = "Empty",
            apiUrl = "https://1.2.3.4:8443/E",
            trustSelfSigned = true,
            certSha256 = null,
            shareDomain = null,
            keys = emptyList(),
        )
        val parsed = BackupCodec.import(BackupCodec.exportSingleServer(server))
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(1, v2.servers.size)
        assertTrue(v2.servers[0].keys.isEmpty())
    }

    @Test
    fun backupFileNameFormat() {
        // 9 Dec 2026 21:00 -> outline_SG-FREE_2026-12-09_21-00.json
        val ts = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026)
            set(java.util.Calendar.MONTH, java.util.Calendar.DECEMBER)
            set(java.util.Calendar.DAY_OF_MONTH, 9)
            set(java.util.Calendar.HOUR_OF_DAY, 21)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("outline_SG-FREE_2026-12-09_21-00.json", BackupCodec.backupFileName("SG-FREE", ts))
    }

    @Test
    fun backupFileNameSanitisesUnsafeChars() {
        val ts = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.YEAR, 2026)
            set(java.util.Calendar.MONTH, java.util.Calendar.DECEMBER)
            set(java.util.Calendar.DAY_OF_MONTH, 9)
            set(java.util.Calendar.HOUR_OF_DAY, 21)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
        val name = BackupCodec.backupFileName("My Server / JP", ts)
        assertEquals("outline_My_Server_JP_2026-12-09_21-00.json", name)
        assertEquals("outline_server_2026-12-09_21-00.json", BackupCodec.backupFileName("  ", ts))
    }

    // ---------- v1.0.8: movedFromServer survives backup/restore ----------

    @Test
    fun v2RoundTripPreservesMovedFromServer() {
        val server = v2Server().copy(
            keys = listOf(
                v2Server().keys[0].copy(movedFromServer = "SG-FREE"),
                v2Server().keys[1].copy(movedFromServer = null),
            ),
        )
        val parsed = BackupCodec.import(BackupCodec.exportFull(listOf(server)))
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(listOf(server), v2.servers)
        assertEquals("SG-FREE", v2.servers[0].keys[0].movedFromServer)
        assertNull(v2.servers[0].keys[1].movedFromServer)
    }

    @Test
    fun v2ImportWithoutMovedFromServerMeansNeverMoved() {
        // Files written before v1.0.8 have no movedFromServer field at all.
        val json = """{"version":2,"servers":[{"name":"S","apiUrl":"https://1.2.3.4:8443/X","trustSelfSigned":true,"keys":[
            {"name":"Alice","password":"pw-1"}
        ]}]}"""
        val parsed = BackupCodec.import(json)
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertNull(v2.servers[0].keys[0].movedFromServer)
    }

    // ---------- v1.0.9: sales ledger + createdAt + flags ----------

    @Test
    fun v2RoundTripPreservesSalesCreatedAtAndFlags() {
        val server = BackupCodec.FullBackupServer(
            name = "SG-FREE",
            apiUrl = "https://1.2.3.4:8443/S",
            trustSelfSigned = true,
            certSha256 = null,
            shareDomain = null,
            keys = listOf(
                BackupCodec.FullBackupKey(
                    name = "Alice",
                    password = "pw-1",
                    dataLimitBytes = 400_000_000_000L,
                    expiresAtEpochMs = 1_800_000_000_000L,
                    isCredit = false,
                    priceKs = 4_000L,
                    paidAtEpochMs = null,
                    createdAtEpochMs = 1_767_000_000_000L,
                    dontCount = true,
                    isTelegram = true,
                    isViber = false,
                ),
                BackupCodec.FullBackupKey(
                    name = "Bob",
                    password = "pw-2",
                    dataLimitBytes = null,
                    expiresAtEpochMs = null,
                    isCredit = true,
                    priceKs = 7_000L,
                    paidAtEpochMs = 1_767_100_000_000L,
                    createdAtEpochMs = null,
                    dontCount = false,
                    isTelegram = false,
                    isViber = true,
                ),
            ),
            sales = listOf(
                BackupCodec.FullBackupSale(
                    keyId = "1", keyName = "Alice",
                    createdAtEpochMs = 1_767_000_000_000L,
                    termMonths = 1, termDays = null, priceKs = 4_000L,
                    isCredit = false, paidAtEpochMs = null, dontCount = true,
                ),
                BackupCodec.FullBackupSale(
                    keyId = "2", keyName = "Bob",
                    createdAtEpochMs = 1_767_100_000_000L,
                    termMonths = 2, termDays = null, priceKs = 7_000L,
                    isCredit = true, paidAtEpochMs = 1_767_100_000_000L, dontCount = false,
                ),
            ),
        )
        val parsed = BackupCodec.import(BackupCodec.exportFull(listOf(server)))
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(listOf(server), v2.servers)
        // Spot-check the new fields, not just data-class equality:
        val alice = v2.servers[0].keys[0]
        assertEquals(1_767_000_000_000L, alice.createdAtEpochMs)
        assertTrue(alice.dontCount)
        assertTrue(alice.isTelegram)
        assertFalse(alice.isViber)
        assertTrue(v2.servers[0].keys[1].isViber)
        assertNull(v2.servers[0].keys[1].createdAtEpochMs)
        assertEquals(2, v2.servers[0].sales.size)
        assertEquals(1, v2.servers[0].sales[0].termMonths)
        assertEquals(4_000L, v2.servers[0].sales[0].priceKs)
        assertTrue(v2.servers[0].sales[0].dontCount)
        assertTrue(v2.servers[0].sales[1].isCredit)
        assertEquals(1_767_100_000_000L, v2.servers[0].sales[1].paidAtEpochMs)
    }

    @Test
    fun v2OldFormatWithoutSalesAndNewKeyFieldsImportsWithDefaults() {
        // A v2 file written before v1.0.9: no "sales" array, no createdAt /
        // dontCount / isTelegram / isViber on the keys. It must import
        // fine, with the new fields at their defaults.
        val json = """{"version":2,"servers":[{"name":"S","apiUrl":"https://1.2.3.4:8443/X","trustSelfSigned":true,"keys":[
            {"name":"Alice","password":"pw-1","dataLimitBytes":400000000000,"expiresAtEpochMs":1800000000000,"isCredit":true,"priceKs":4000}
        ]}]}"""
        val parsed = BackupCodec.import(json)
        val v2 = parsed as BackupCodec.BackupFile.V2
        val key = v2.servers[0].keys[0]
        assertNull(key.createdAtEpochMs)
        assertFalse(key.dontCount)
        assertFalse(key.isTelegram)
        assertFalse(key.isViber)
        assertTrue(v2.servers[0].sales.isEmpty())
        // The old meta still parses exactly as before.
        assertEquals(1_800_000_000_000L, key.expiresAtEpochMs)
        assertTrue(key.isCredit)
        assertEquals(4_000L, key.priceKs)
    }

    @Test
    fun v2ExportWithoutSalesOmitsSalesArray() {
        // A server with no sales exports exactly like before (no "sales"
        // key at all), so old readers see an unchanged shape.
        val json = BackupCodec.exportFull(listOf(v2Server()))
        assertFalse(json.contains("\"sales\""))
    }

    @Test
    fun v2ImportSkipsMalformedSaleEntries() {
        // One bad sale row must not reject the whole backup.
        val json = """{"version":2,"servers":[{"name":"S","apiUrl":"https://1.2.3.4:8443/X","trustSelfSigned":true,"keys":[
            {"name":"Alice","password":"pw-1"}
        ],"sales":[
            {"keyId":"1","keyName":"Alice","createdAtEpochMs":1767000000000,"termMonths":1,"priceKs":4000},
            {"keyName":"NoId","createdAtEpochMs":1767000000000},
            {"keyId":"2","keyName":"NoTime"}
        ]}]}"""
        val parsed = BackupCodec.import(json)
        val v2 = parsed as BackupCodec.BackupFile.V2
        assertEquals(1, v2.servers[0].sales.size)
        assertEquals("Alice", v2.servers[0].sales[0].keyName)
        assertEquals(1, v2.servers[0].sales[0].termMonths)
        assertNull(v2.servers[0].sales[0].termDays)
    }
}