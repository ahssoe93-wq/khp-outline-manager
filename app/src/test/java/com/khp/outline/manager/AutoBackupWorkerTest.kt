package com.khp.outline.manager

import androidx.work.ListenableWorker
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.TelegramSender
import com.khp.outline.manager.worker.ServerBackupOutcome
import com.khp.outline.manager.worker.autoBackupCaption
import com.khp.outline.manager.worker.decideWorkResult
import com.khp.outline.manager.worker.sendServerBackup
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
