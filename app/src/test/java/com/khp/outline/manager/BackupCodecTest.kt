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
}
