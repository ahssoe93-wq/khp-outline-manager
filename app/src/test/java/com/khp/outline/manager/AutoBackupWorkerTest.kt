package com.khp.outline.manager

import androidx.work.ListenableWorker
import com.khp.outline.manager.data.AutoBackupEntry
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.TelegramSender
import com.khp.outline.manager.worker.ServerBackupOutcome
import com.khp.outline.manager.worker.autoBackupCaption
import com.khp.outline.manager.worker.combinedBackupCaption
import com.khp.outline.manager.worker.combinedBackupFileName
import com.khp.outline.manager.worker.decideWorkResult
import com.khp.outline.manager.worker.sendAllServerBackups
import com.khp.outline.manager.worker.sendCombinedBackup
import com.khp.outline.manager.worker.sendServerBackup
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.7: auto-backup worker core (send loop + retry decision + caption). */
class AutoBackupWorkerTest {

    private fun ts(): Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2026)
        set(Calendar.MONTH, Calendar.DECEMBER)
        set(Calendar.DAY_OF_MONTH, 9)
        set(Calendar.HOUR_OF_DAY, 21)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val settings = AutoBackupSettings(
        enabled = true,
        botToken = "TOKEN",
        chatId1 = "111",
        chatId2 = "222",
    )

    @Test
    fun captionFormat() {
        assertEquals("🤎SG-FREE_2026-12-09_21-00", autoBackupCaption("SG-FREE", ts()))
    }

    @Test
    fun targetChatsSkipsBlanks() {
        assertEquals(listOf("111", "222"), settings.targetChats())
        assertEquals(
            listOf("111"),
            AutoBackupSettings(true, "T", " 111 ", "").targetChats(),
        )
        assertEquals(emptyList<String>(), AutoBackupSettings(true, "T", "", "  ").targetChats())
    }

    @Test
    fun sendServerBackupSendsToBothChats() = runBlocking {
        val sentTo = mutableListOf<String>()
        var fileNameSeen = ""
        var captionSeen = ""
        val outcome = sendServerBackup("SG-FREE", """{"version":2}""", settings, ts()) { chatId, _, fileName, caption ->
            sentTo += chatId
            fileNameSeen = fileName
            captionSeen = caption
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(ServerBackupOutcome("SG-FREE", sentToChats = 2, networkError = false), outcome)
        assertEquals(listOf("111", "222"), sentTo)
        assertEquals("outline_SG-FREE_2026-12-09_21-00.json", fileNameSeen)
        assertEquals("🤎SG-FREE_2026-12-09_21-00", captionSeen)
    }

    @Test
    fun sendServerBackupSkipsBlankSecondChat() = runBlocking {
        val oneChat = AutoBackupSettings(true, "T", "111", "")
        val sentTo = mutableListOf<String>()
        val outcome = sendServerBackup("SG-FREE", "{}", oneChat, ts()) { chatId, _, _, _ ->
            sentTo += chatId
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(1, outcome.sentToChats)
        assertEquals(listOf("111"), sentTo)
    }

    @Test
    fun sendServerBackupReportsNetworkError() = runBlocking {
        val outcome = sendServerBackup("SG-FREE", "{}", settings, ts()) { _, _, _, _ ->
            TelegramSender.TelegramSendResult.NetworkError
        }
        assertEquals(ServerBackupOutcome("SG-FREE", sentToChats = 0, networkError = true), outcome)
    }

    @Test
    fun sendServerBackupHttpErrorIsNotNetworkError() = runBlocking {
        // Bad token / bad chat: retrying won't help, so no retry flag.
        val outcome = sendServerBackup("SG-FREE", "{}", settings, ts()) { _, _, _, _ ->
            TelegramSender.TelegramSendResult.HttpError(401)
        }
        assertEquals(ServerBackupOutcome("SG-FREE", sentToChats = 0, networkError = false), outcome)
    }

    @Test
    fun decideWorkResultRetriesOnlyOnTotalNetworkFailure() {
        // Nothing sent anywhere + network error -> retry.
        val retry = decideWorkResult(
            listOf(ServerBackupOutcome("SG", 0, true), ServerBackupOutcome("JP", 0, true)),
        )
        assertTrue(retry is ListenableWorker.Result.Retry)
        // Partial success -> success (failures retry on the next daily run).
        val partial = decideWorkResult(
            listOf(ServerBackupOutcome("SG", 2, false), ServerBackupOutcome("JP", 0, true)),
        )
        assertTrue(partial is ListenableWorker.Result.Success)
        // Total failure but a config error (not network) -> success, no retry loop.
        val config = decideWorkResult(listOf(ServerBackupOutcome("SG", 0, false)))
        assertTrue(config is ListenableWorker.Result.Success)
        // No servers at all -> success.
        assertTrue(decideWorkResult(emptyList()) is ListenableWorker.Result.Success)
    }

    // ---------- v1.0.12: combined all-servers backup ----------

    /** Two bot entries with distinct placeholder tokens + chats; the third is incomplete. */
    private val twoBotSettings = AutoBackupSettings(
        enabled = true,
        entries = listOf(
            AutoBackupEntry("TOKEN-A", "111"),
            AutoBackupEntry("TOKEN-B", "222"),
            AutoBackupEntry("TOKEN-C", ""),
        ),
    )

    private fun fullServer(name: String, keyName: String) = BackupCodec.FullBackupServer(
        name = name,
        apiUrl = "https://1.2.3.4:8443/$name",
        trustSelfSigned = true,
        certSha256 = null,
        shareDomain = null,
        keys = listOf(
            BackupCodec.FullBackupKey(
                name = keyName,
                password = "pw-$keyName",
                dataLimitBytes = null,
                expiresAtEpochMs = null,
                isCredit = false,
                priceKs = 4_000L,
                paidAtEpochMs = null,
            ),
        ),
        sales = listOf(
            BackupCodec.FullBackupSale(
                keyId = "1",
                keyName = keyName,
                createdAtEpochMs = 1_767_000_000_000L,
                termMonths = 1,
                termDays = null,
                priceKs = 4_000L,
            ),
        ),
    )

    @Test
    fun combinedBackupFileNameAndCaption() {
        assertEquals("outline_ALL_SERVERS_2026-12-09_21-00.json", combinedBackupFileName(ts()))
        assertEquals("🤎ALL_SERVERS_2026-12-09_21-00", combinedBackupCaption(ts()))
    }

    @Test
    fun sendCombinedBackupSendsFullExportToEveryBotEntry() = runBlocking {
        val servers = listOf(fullServer("SG-FREE", "Alice"), fullServer("JP-FREE", "Bob"))
        val json = BackupCodec.exportFull(servers)
        val sentTo = mutableListOf<String>()
        var fileNameSeen = ""
        var captionSeen = ""
        var bytesSeen = ByteArray(0)
        val outcome = sendCombinedBackup(json, twoBotSettings, ts()) { chatId, bytes, fileName, caption ->
            sentTo += chatId
            bytesSeen = bytes
            fileNameSeen = fileName
            captionSeen = caption
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(ServerBackupOutcome("ALL_SERVERS", sentToChats = 2, networkError = false), outcome)
        // Both complete entries got it; the incomplete entry (blank chat) was skipped.
        assertEquals(listOf("111", "222"), sentTo)
        assertEquals("outline_ALL_SERVERS_2026-12-09_21-00.json", fileNameSeen)
        assertEquals("🤎ALL_SERVERS_2026-12-09_21-00", captionSeen)
        // Content: the existing full-backup v2 JSON — all servers, keys + sales.
        val parsed = BackupCodec.import(bytesSeen.toString(Charsets.UTF_8))
        assertTrue(parsed is BackupCodec.BackupFile.V2)
        assertEquals(servers, (parsed as BackupCodec.BackupFile.V2).servers)
    }

    @Test
    fun sendAllServerBackupsSendsPerServerFirstCombinedLast() = runBlocking {
        val servers = listOf(fullServer("SG-FREE", "Alice"), fullServer("JP-FREE", "Bob"))
        val fileNames = mutableListOf<String>()
        val bytesByFile = mutableMapOf<String, ByteArray>()
        val outcomes = sendAllServerBackups(servers, twoBotSettings, ts()) { _, bytes, fileName, _ ->
            fileNames += fileName
            bytesByFile.putIfAbsent(fileName, bytes)
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(
            listOf("SG-FREE", "JP-FREE", "ALL_SERVERS"),
            outcomes.map { it.serverName },
        )
        assertTrue(outcomes.all { it.sentToChats == 2 && !it.networkError })
        // Order: per-server files first (each to both chats), combined last.
        assertEquals(
            listOf(
                "outline_SG-FREE_2026-12-09_21-00.json",
                "outline_SG-FREE_2026-12-09_21-00.json",
                "outline_JP-FREE_2026-12-09_21-00.json",
                "outline_JP-FREE_2026-12-09_21-00.json",
                "outline_ALL_SERVERS_2026-12-09_21-00.json",
                "outline_ALL_SERVERS_2026-12-09_21-00.json",
            ),
            fileNames,
        )
        // One run timestamp shared by every file.
        assertTrue(fileNames.all { it.contains("2026-12-09_21-00") })
        // Per-server files are unchanged: one server each.
        val sg = BackupCodec.import(
            bytesByFile.getValue("outline_SG-FREE_2026-12-09_21-00.json").toString(Charsets.UTF_8),
        ) as BackupCodec.BackupFile.V2
        assertEquals(listOf(servers[0]), sg.servers)
        // Combined file holds ALL servers (keys + sales).
        val combined = BackupCodec.import(
            bytesByFile.getValue("outline_ALL_SERVERS_2026-12-09_21-00.json").toString(Charsets.UTF_8),
        ) as BackupCodec.BackupFile.V2
        assertEquals(servers, combined.servers)
    }

    @Test
    fun sendAllServerBackupsSkipsCombinedWithZeroServers() = runBlocking {
        var calls = 0
        val outcomes = sendAllServerBackups(emptyList(), twoBotSettings, ts()) { _, _, _, _ ->
            calls++
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(0, calls)
        assertTrue(outcomes.isEmpty())
        assertTrue(decideWorkResult(outcomes) is ListenableWorker.Result.Success)
    }

    @Test
    fun failedCombinedSendDoesNotBlockPerServerSends() = runBlocking {
        val servers = listOf(fullServer("SG-FREE", "Alice"), fullServer("JP-FREE", "Bob"))
        val sentFiles = mutableListOf<String>()
        val outcomes = sendAllServerBackups(servers, twoBotSettings, ts()) { _, _, fileName, _ ->
            sentFiles += fileName
            if (fileName.contains("ALL_SERVERS")) throw RuntimeException("boom")
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(listOf("SG-FREE", "JP-FREE", "ALL_SERVERS"), outcomes.map { it.serverName })
        // Per-server files went out to both chats before the combined send threw.
        assertEquals(2, outcomes[0].sentToChats)
        assertEquals(2, outcomes[1].sentToChats)
        assertEquals(0, outcomes[2].sentToChats)
        assertFalse(outcomes[2].networkError)
        assertEquals(5, sentFiles.size)
        assertTrue(sentFiles.take(4).none { it.contains("ALL_SERVERS") })
        // The run still succeeds — the per-server backups are out.
        assertTrue(decideWorkResult(outcomes) is ListenableWorker.Result.Success)

        // A NetworkError result (not a throw) is contained the same way.
        val outcomes2 = sendAllServerBackups(servers, twoBotSettings, ts()) { _, _, fileName, _ ->
            if (fileName.contains("ALL_SERVERS")) TelegramSender.TelegramSendResult.NetworkError
            else TelegramSender.TelegramSendResult.Success
        }
        assertTrue(outcomes2[2].networkError)
        assertEquals(2, outcomes2[0].sentToChats)
        assertTrue(decideWorkResult(outcomes2) is ListenableWorker.Result.Success)
    }

    @Test
    fun failedPerServerSendDoesNotBlockCombined() = runBlocking {
        val servers = listOf(fullServer("SG-FREE", "Alice"), fullServer("JP-FREE", "Bob"))
        val sentFiles = mutableListOf<String>()
        val outcomes = sendAllServerBackups(servers, twoBotSettings, ts()) { _, _, fileName, _ ->
            sentFiles += fileName
            if (fileName.contains("SG-FREE")) throw RuntimeException("boom")
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(listOf("SG-FREE", "JP-FREE", "ALL_SERVERS"), outcomes.map { it.serverName })
        assertEquals(0, outcomes[0].sentToChats)
        assertEquals(2, outcomes[1].sentToChats)
        assertEquals(2, outcomes[2].sentToChats)
        assertTrue(sentFiles.contains("outline_ALL_SERVERS_2026-12-09_21-00.json"))
    }
}
