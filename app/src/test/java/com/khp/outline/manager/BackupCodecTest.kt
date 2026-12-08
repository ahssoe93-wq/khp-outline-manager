package com.khp.outline.manager

import com.khp.outline.manager.data.BackupCodec
import org.junit.Assert.assertEquals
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
}