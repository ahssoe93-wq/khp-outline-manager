package com.khp.outline.manager

import com.khp.outline.manager.data.AutoBackupEntry
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.TelegramSender
import com.khp.outline.manager.data.decodeBackupEntries
import com.khp.outline.manager.data.encodeBackupEntries
import com.khp.outline.manager.data.migrateLegacyToEntries
import com.khp.outline.manager.worker.ServerBackupOutcome
import com.khp.outline.manager.worker.sendServerBackup
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.11: two-bot auto backup — migration, entry persistence, send-target skipping. */
class AutoBackupEntriesTest {

    private fun ts(): Long = Calendar.getInstance().apply {
        set(Calendar.YEAR, 2026)
        set(Calendar.MONTH, Calendar.DECEMBER)
        set(Calendar.DAY_OF_MONTH, 9)
        set(Calendar.HOUR_OF_DAY, 21)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    // ------------------------------------------------------------ migration ---

    @Test
    fun migrationSplitsOldTokenAcrossBothChats() {
        assertEquals(
            listOf(AutoBackupEntry("TOKEN1", "111"), AutoBackupEntry("TOKEN1", "222")),
            migrateLegacyToEntries("TOKEN1", "111", "222"),
        )
    }

    @Test
    fun migrationDropsBlankChat() {
        assertEquals(
            listOf(AutoBackupEntry("TOKEN1", "111")),
            migrateLegacyToEntries("TOKEN1", "111", ""),
        )
        assertEquals(
            listOf(AutoBackupEntry("TOKEN1", "222")),
            migrateLegacyToEntries("TOKEN1", "", " 222 "),
        )
    }

    @Test
    fun migrationKeepsTokenOnlyEntryWhenBothChatsBlank() {
        assertEquals(
            listOf(AutoBackupEntry("TOKEN1", "")),
            migrateLegacyToEntries("TOKEN1", "", "  "),
        )
    }

    @Test
    fun migrationOfEmptySettingsIsEmpty() {
        assertEquals(emptyList<AutoBackupEntry>(), migrateLegacyToEntries("", "", ""))
    }

    @Test
    fun legacyConstructorBuildsEntries() {
        val settings = AutoBackupSettings(enabled = true, botToken = "TOKEN1", chatId1 = "111", chatId2 = "222")
        assertEquals(
            listOf(AutoBackupEntry("TOKEN1", "111"), AutoBackupEntry("TOKEN1", "222")),
            settings.entries,
        )
        assertEquals(listOf("111", "222"), settings.targetChats())
    }

    // ------------------------------------------------------------- defaults ---

    @Test
    fun defaultSettingsHaveTwoEmptyEntries() {
        val settings = AutoBackupSettings()
        assertEquals(2, settings.entries.size)
        assertTrue(settings.entries.all { it.botToken.isEmpty() && it.chatId.isEmpty() })
        assertEquals(emptyList<AutoBackupEntry>(), settings.sendTargets())
    }

    // ----------------------------------------------------- encode / decode ---

    @Test
    fun twoEntriesPersistThroughSaveLoadEncoding() {
        val entries = listOf(AutoBackupEntry("TOKEN1", "111"), AutoBackupEntry("TOKEN2", "222"))
        assertEquals(entries, decodeBackupEntries(encodeBackupEntries(entries)))
    }

    @Test
    fun encodingRoundTripsSpecialCharacters() {
        val entries = listOf(AutoBackupEntry("TO\"KEN\\1", "111"), AutoBackupEntry("", ""))
        assertEquals(entries, decodeBackupEntries(encodeBackupEntries(entries)))
    }

    @Test
    fun decodingMalformedInputDoesNotThrow() {
        assertEquals(emptyList<AutoBackupEntry>(), decodeBackupEntries("not json at all"))
        assertEquals(emptyList<AutoBackupEntry>(), decodeBackupEntries(""))
    }

    // --------------------------------------------------------- send targets ---

    @Test
    fun incompleteEntriesAreSkippedWhenResolvingSendTargets() {
        val settings = AutoBackupSettings(
            enabled = true,
            entries = listOf(
                AutoBackupEntry("TOKEN1", "111"),
                AutoBackupEntry("", "222"), // blank token
                AutoBackupEntry("TOKEN2", ""), // blank chat
                AutoBackupEntry("  ", "  "), // whitespace only
                AutoBackupEntry("TOKEN3", " 333 "), // trims, kept
            ),
        )
        assertEquals(
            listOf(AutoBackupEntry("TOKEN1", "111"), AutoBackupEntry("TOKEN3", "333")),
            settings.sendTargets(),
        )
        assertEquals(listOf("111", "333"), settings.targetChats())
    }

    @Test
    fun sendServerBackupSendsOncePerBotEntry() = runBlocking {
        val settings = AutoBackupSettings(
            enabled = true,
            entries = listOf(AutoBackupEntry("TOKEN1", "111"), AutoBackupEntry("TOKEN2", "222")),
        )
        val sentTo = mutableListOf<String>()
        val outcome = sendServerBackup("SG-FREE", """{"version":2}""", settings, ts()) { chatId, _, _, _ ->
            sentTo += chatId
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(ServerBackupOutcome("SG-FREE", sentToChats = 2, networkError = false), outcome)
        assertEquals(listOf("111", "222"), sentTo)
    }

    @Test
    fun sendServerBackupSkipsIncompleteEntries() = runBlocking {
        val settings = AutoBackupSettings(
            enabled = true,
            entries = listOf(
                AutoBackupEntry("TOKEN1", "111"),
                AutoBackupEntry("", "222"),
                AutoBackupEntry("TOKEN2", ""),
            ),
        )
        val sentTo = mutableListOf<String>()
        val outcome = sendServerBackup("SG-FREE", "{}", settings, ts()) { chatId, _, _, _ ->
            sentTo += chatId
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(1, outcome.sentToChats)
        assertEquals(listOf("111"), sentTo)
    }

    @Test
    fun sendServerBackupWithNoCompleteEntrySendsNothing() = runBlocking {
        val settings = AutoBackupSettings(
            enabled = true,
            entries = listOf(AutoBackupEntry("", ""), AutoBackupEntry("TOKEN1", "")),
        )
        var called = false
        val outcome = sendServerBackup("SG-FREE", "{}", settings, ts()) { _, _, _, _ ->
            called = true
            TelegramSender.TelegramSendResult.Success
        }
        assertEquals(ServerBackupOutcome("SG-FREE", sentToChats = 0, networkError = false), outcome)
        assertEquals(false, called)
    }
}
