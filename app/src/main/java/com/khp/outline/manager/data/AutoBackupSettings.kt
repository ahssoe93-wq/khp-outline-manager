package com.khp.outline.manager.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * v1.0.7: daily auto-backup settings — entered once by the user in
 * Settings (toggle + bot token + 2 chat IDs + Backup now button).
 * v1.0.11: TWO bots — settings hold an [entries] list, one entry per
 * bot (bot token + its paired chat ID); each backup file is sent once
 * per entry, that bot -> its own chat ID.
 *
 * The bot token IS a secret (it can send as the backup bot), so it lives
 * in EncryptedSharedPreferences backed by the Android Keystore — the same
 * pattern as [SecureStore] — NOT in plain prefs, never hardcoded, never
 * logged. The enabled flag and chat IDs share the same encrypted store
 * for simplicity.
 *
 * MIGRATION (v1.0.11): the old single-token keys ([KEY_BOT_TOKEN],
 * [KEY_CHAT_ID_1], [KEY_CHAT_ID_2]) are still read on load when the new
 * [KEY_ENTRIES] key is absent, and migrated via
 * [migrateLegacyToEntries] — entry 1 = (old token, old chat 1),
 * entry 2 = (old token, old chat 2), blank chat IDs dropped. The old
 * keys are never deleted on load. Once saved, [KEY_ENTRIES] wins.
 *
 * v1.0.16 (Phase 2, item 2): [backupHour] — the hour (0-23, local
 * time) the daily backup is sent, minutes fixed at :00. Older saved
 * settings have no hour key: they load as [DEFAULT_BACKUP_HOUR]
 * (09:00 — before this the schedule had no fixed hour at all, the
 * first run landing ~24h after the toggle, so 09:00 is the new
 * default, not a change to any already-running schedule: a running
 * schedule is only re-enqueued when the toggle or the hour changes).
 * The UI wave reads/writes these through [loadAutoBackupSettings] /
 * [saveAutoBackupSettings] and (un)schedules the worker with
 * [com.khp.outline.manager.worker.scheduleAutoBackup] /
 * [com.khp.outline.manager.worker.cancelAutoBackup] /
 * [com.khp.outline.manager.worker.rescheduleAutoBackup].
 */

/** One backup bot: its token and the chat ID it sends to. */
data class AutoBackupEntry(
    val botToken: String = "",
    val chatId: String = "",
) {
    /** Complete only when BOTH parts are present — blanks are skipped at send time. */
    fun isComplete(): Boolean = botToken.isNotBlank() && chatId.isNotBlank()

    fun trimmed(): AutoBackupEntry = copy(botToken = botToken.trim(), chatId = chatId.trim())
}

data class AutoBackupSettings(
    val enabled: Boolean = false,
    val entries: List<AutoBackupEntry> = DEFAULT_ENTRIES,
    /** v1.0.16 (Phase 2, item 2): daily backup hour, local time, 0-23, minutes fixed at :00. */
    val backupHour: Int = DEFAULT_BACKUP_HOUR,
    /**
     * v1.0.18 (item 2): the backup MINUTE (0-59, local time) — the
     * phone-style AM/PM picker lets the user pick down to the minute,
     * so Time 1 is no longer fixed at :00. Older saves have no minute
     * key: they load as 0, so an existing 09:00 schedule stays 09:00.
     */
    val backupMinute: Int = 0,
    /**
     * v1.0.17 (item 2): the SECOND daily backup hour, local time,
     * 0-23, minutes fixed at :00. NULL = unset — the user explicitly
     * rejected a fixed second default (no 21:00), so a fresh install
     * sends once a day (Time 1 only) until he picks Time 2 himself
     * in Settings. Stored as -1 when unset (see [KEY_BACKUP_HOUR_2]).
     */
    val backupHour2: Int? = null,
    /**
     * v1.0.18 (item 2): Time 2's minute (0-59). NULL = unset, like
     * [backupHour2]; a set Time 2 with no minute key loads as 0.
     */
    val backupMinute2: Int? = null,
    /**
     * v1.0.18 (item 3): the BACKUP password — locks the bot tokens +
     * chat IDs inside backup files (see [BackupSecrets]). Blank = no
     * secrets in the file (today's behaviour). The password itself is
     * never written into any backup file; it lives here in the
     * encrypted prefs next to the tokens, and restore asks for it
     * when it is not stored (e.g. after reinstall).
     */
    val backupPassword: String = "",
    /**
     * v1.0.18 (item 6): send a backup after every key change
     * (create / delete / renew / move), batched 2 minutes. Default
     * ON. Only applies while [enabled] is on and a bot is configured.
     */
    val backupOnKeyChange: Boolean = true,
    /**
     * v1.0.18 (item 8): send today's sales as a Telegram text message
     * at 00:00. Default OFF. Nothing is sent on a zero-sale day.
     */
    val dailySalesReport: Boolean = false,
) {
    companion object {
        /** Encrypted prefs file name. */
        const val PREFS_NAME = "khp_auto_backup_secure"

        /** Storage keys (stable — do not rename; the worker reads them). */
        const val KEY_ENABLED = "auto_backup_enabled"

        /** v1.0.16: daily backup hour (0-23). Absent in older saves = default. */
        const val KEY_BACKUP_HOUR = "auto_backup_hour"

        /** v1.0.18 (item 2): daily backup minute (0-59). Absent in older saves = 0. */
        const val KEY_BACKUP_MINUTE = "auto_backup_minute"

        /** v1.0.17: second daily backup hour (0-23); -1 / absent = unset. */
        const val KEY_BACKUP_HOUR_2 = "auto_backup_hour_2"

        /** v1.0.18 (item 2): second daily backup minute (0-59); -1 / absent = unset. */
        const val KEY_BACKUP_MINUTE_2 = "auto_backup_minute_2"

        /** v1.0.18 (item 3): backup password — locks bot entries in the file. Absent = blank. */
        const val KEY_BACKUP_PASSWORD = "auto_backup_password"

        /** v1.0.18 (item 6): backup on key change. Absent = ON (the default). */
        const val KEY_BACKUP_ON_KEY_CHANGE = "auto_backup_on_key_change"

        /** v1.0.18 (item 8): daily sales report at 00:00. Absent = OFF (the default). */
        const val KEY_DAILY_SALES_REPORT = "daily_sales_report"

        /** v1.0.16: the default backup hour — 09:00 local time. */
        const val DEFAULT_BACKUP_HOUR = 9

        /** v1.0.11: JSON array of {token, chat} objects, see [encodeBackupEntries]. */
        const val KEY_ENTRIES = "auto_backup_entries"

        /** Legacy (pre-v1.0.11) keys — read for migration only, never deleted. */
        const val KEY_BOT_TOKEN = "auto_backup_bot_token"
        const val KEY_CHAT_ID_1 = "auto_backup_chat_id_1"
        const val KEY_CHAT_ID_2 = "auto_backup_chat_id_2"

        /** First-open default: two empty entries, matching the v1.0.11 sample. */
        val DEFAULT_ENTRIES: List<AutoBackupEntry> =
            listOf(AutoBackupEntry(), AutoBackupEntry())
    }

    /**
     * Legacy constructor (pre-v1.0.11 single token + two chats) — kept so
     * existing callers/tests keep compiling; builds entries via migration.
     */
    constructor(
        enabled: Boolean,
        botToken: String,
        chatId1: String,
        chatId2: String,
    ) : this(enabled, migrateLegacyToEntries(botToken, chatId1, chatId2))

    /**
     * Legacy read compat: the first non-blank token / the first two chats.
     * [com.khp.outline.manager.MainViewModel.backupNow] guards on these,
     * so they must reflect ANY configured entry, not just entry 1.
     */
    val botToken: String
        get() = entries.firstOrNull { it.botToken.isNotBlank() }?.botToken.orEmpty()
    val chatId1: String get() = entries.getOrNull(0)?.chatId.orEmpty()
    val chatId2: String get() = entries.getOrNull(1)?.chatId.orEmpty()

    /**
     * Complete entries (token + chat ID both non-blank), in order — the
     * send targets. One backup file goes to each of these, that entry's
     * bot -> that entry's chat ID. Blank/incomplete entries are skipped.
     */
    fun sendTargets(): List<AutoBackupEntry> =
        entries.map { it.trimmed() }.filter { it.isComplete() }

    /** Non-blank chat IDs, in send order (legacy read compat). */
    fun targetChats(): List<String> = sendTargets().map { it.chatId }
}

/**
 * Migrate pre-v1.0.11 single-token settings into entries: entry 1 =
 * (old token, old chat 1), entry 2 = (old token, old chat 2), dropping
 * entries whose chat ID is blank. If the token exists but both chat IDs
 * are blank, keep one entry holding the token so it is not lost.
 * Pure / unit-testable.
 */
fun migrateLegacyToEntries(
    botToken: String,
    chatId1: String,
    chatId2: String,
): List<AutoBackupEntry> {
    val token = botToken.trim()
    val chats = listOf(chatId1.trim(), chatId2.trim()).filter { it.isNotEmpty() }
    if (chats.isNotEmpty()) return chats.map { AutoBackupEntry(token, it) }
    return if (token.isNotEmpty()) listOf(AutoBackupEntry(token, "")) else emptyList()
}

/** Encode entries as a JSON array of {"token": ..., "chat": ...} objects. Pure / unit-testable. */
fun encodeBackupEntries(entries: List<AutoBackupEntry>): String =
    entries.joinToString(separator = ",", prefix = "[", postfix = "]") { entry ->
        """{"token":${jsonString(entry.botToken)},"chat":${jsonString(entry.chatId)}}"""
    }

private fun jsonString(value: String): String = buildString {
    append('"')
    for (c in value) {
        when (c) {
            '"' -> append("\\\"")
            '\\' -> append("\\\\")
            '\n' -> append("\\n")
            '\r' -> append("\\r")
            '\t' -> append("\\t")
            else -> if (c < ' ') append("\\u%04x".format(c.code)) else append(c)
        }
    }
    append('"')
}

/**
 * Decode [encodeBackupEntries] output. Hand-rolled (org.json is an
 * Android stub under plain JVM unit tests) — tolerates malformed input
 * by returning whatever complete objects it can find. Pure / unit-testable.
 */
fun decodeBackupEntries(json: String): List<AutoBackupEntry> {
    val entries = mutableListOf<AutoBackupEntry>()
    var i = 0
    fun readString(start: Int): Pair<String, Int>? {
        if (start >= json.length || json[start] != '"') return null
        val out = StringBuilder()
        var j = start + 1
        while (j < json.length) {
            val c = json[j]
            when {
                c == '\\' && j + 1 < json.length -> {
                    when (val e = json[j + 1]) {
                        '"' -> out.append('"')
                        '\\' -> out.append('\\')
                        'n' -> out.append('\n')
                        'r' -> out.append('\r')
                        't' -> out.append('\t')
                        'u' -> {
                            val hex = json.substring(
                                (j + 2).coerceAtMost(json.length),
                                (j + 6).coerceAtMost(json.length),
                            )
                            out.append(hex.toIntOrNull(16)?.toChar() ?: '?')
                            j += 4
                        }
                        else -> out.append(e)
                    }
                    j += 2
                }
                c == '"' -> return out.toString() to j + 1
                else -> {
                    out.append(c)
                    j++
                }
            }
        }
        return null
    }
    while (i < json.length) {
        if (json[i] != '{') {
            i++
            continue
        }
        var token = ""
        var chat = ""
        var j = i + 1
        while (j < json.length && json[j] != '}') {
            val key = readString(json.indexOf('"', j).takeIf { it >= 0 } ?: break)
                ?: break
            j = key.second
            val colon = json.indexOf(':', j)
            if (colon < 0) break
            val valueStart = json.indexOf('"', colon)
            if (valueStart < 0) break
            val value = readString(valueStart) ?: break
            when (key.first) {
                "token" -> token = value.first
                "chat" -> chat = value.first
            }
            j = value.second
        }
        if (j < json.length && json[j] == '}') {
            entries += AutoBackupEntry(token, chat)
            i = j + 1
        } else {
            i++
        }
    }
    return entries
}

private fun autoBackupPrefs(context: Context): SharedPreferences {
    val masterKey = MasterKey.Builder(context)
        .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
        .build()
    return EncryptedSharedPreferences.create(
        context,
        AutoBackupSettings.PREFS_NAME,
        masterKey,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )
}

fun loadAutoBackupSettings(context: Context): AutoBackupSettings {
    val prefs = autoBackupPrefs(context)
    val enabled = prefs.getBoolean(AutoBackupSettings.KEY_ENABLED, false)
    // v1.0.16: the backup hour — absent in older saves loads as the
    // default (09:00); out-of-range values are clamped, never trusted.
    val backupHour = prefs.getInt(
        AutoBackupSettings.KEY_BACKUP_HOUR,
        AutoBackupSettings.DEFAULT_BACKUP_HOUR,
    ).coerceIn(0, 23)
    // v1.0.18 (item 2): the backup minute — absent in older saves
    // loads as 0, so an existing 09:00 schedule stays 09:00.
    val backupMinute = prefs.getInt(
        AutoBackupSettings.KEY_BACKUP_MINUTE,
        0,
    ).coerceIn(0, 59)
    // v1.0.17: the second backup hour — -1 / absent = unset (never a
    // fixed default); out-of-range values are treated as unset, never
    // trusted.
    val backupHour2 = prefs.getInt(AutoBackupSettings.KEY_BACKUP_HOUR_2, -1)
        .takeIf { it in 0..23 }
    // v1.0.18 (item 2): Time 2's minute — -1 / absent = unset; a set
    // Time 2 with no minute key loads as 0.
    val backupMinute2 = prefs.getInt(AutoBackupSettings.KEY_BACKUP_MINUTE_2, -1)
        .takeIf { it in 0..59 }
    // v1.0.18 (item 3): the backup password — blank when never set.
    val backupPassword = prefs.getString(AutoBackupSettings.KEY_BACKUP_PASSWORD, "").orEmpty()
    // v1.0.18 (item 6): backup on key change — absent = ON.
    val backupOnKeyChange = prefs.getBoolean(AutoBackupSettings.KEY_BACKUP_ON_KEY_CHANGE, true)
    // v1.0.18 (item 8): daily sales report at 00:00 — absent = OFF.
    val dailySalesReport = prefs.getBoolean(AutoBackupSettings.KEY_DAILY_SALES_REPORT, false)
    // v1.0.11 entries key wins when present.
    val entriesJson = prefs.getString(AutoBackupSettings.KEY_ENTRIES, null)
    if (entriesJson != null) {
        val entries = decodeBackupEntries(entriesJson)
        return AutoBackupSettings(
            enabled = enabled,
            entries = entries.ifEmpty { AutoBackupSettings.DEFAULT_ENTRIES },
            backupHour = backupHour,
            backupMinute = backupMinute,
            backupHour2 = backupHour2,
            backupMinute2 = backupMinute2,
            backupPassword = backupPassword,
            backupOnKeyChange = backupOnKeyChange,
            dailySalesReport = dailySalesReport,
        )
    }
    // No entries yet: migrate the old single-token keys if they exist.
    // The old keys are left in place (readable, never deleted on load).
    val hasLegacy = prefs.contains(AutoBackupSettings.KEY_BOT_TOKEN) ||
        prefs.contains(AutoBackupSettings.KEY_CHAT_ID_1) ||
        prefs.contains(AutoBackupSettings.KEY_CHAT_ID_2)
    if (!hasLegacy) {
        return AutoBackupSettings(
            enabled = enabled,
            entries = AutoBackupSettings.DEFAULT_ENTRIES,
            backupHour = backupHour,
            backupMinute = backupMinute,
            backupHour2 = backupHour2,
            backupMinute2 = backupMinute2,
            backupPassword = backupPassword,
            backupOnKeyChange = backupOnKeyChange,
            dailySalesReport = dailySalesReport,
        )
    }
    val migrated = migrateLegacyToEntries(
        botToken = prefs.getString(AutoBackupSettings.KEY_BOT_TOKEN, "").orEmpty(),
        chatId1 = prefs.getString(AutoBackupSettings.KEY_CHAT_ID_1, "").orEmpty(),
        chatId2 = prefs.getString(AutoBackupSettings.KEY_CHAT_ID_2, "").orEmpty(),
    )
    return AutoBackupSettings(
        enabled = enabled,
        entries = migrated.ifEmpty { AutoBackupSettings.DEFAULT_ENTRIES },
        backupHour = backupHour,
        backupMinute = backupMinute,
        backupHour2 = backupHour2,
        backupMinute2 = backupMinute2,
        backupPassword = backupPassword,
        backupOnKeyChange = backupOnKeyChange,
        dailySalesReport = dailySalesReport,
    )
}

fun saveAutoBackupSettings(context: Context, settings: AutoBackupSettings) {
    // Only the new entries key is written; legacy keys are left untouched.
    autoBackupPrefs(context).edit()
        .putBoolean(AutoBackupSettings.KEY_ENABLED, settings.enabled)
        .putInt(AutoBackupSettings.KEY_BACKUP_HOUR, settings.backupHour.coerceIn(0, 23))
        .putInt(AutoBackupSettings.KEY_BACKUP_MINUTE, settings.backupMinute.coerceIn(0, 59))
        .putInt(AutoBackupSettings.KEY_BACKUP_HOUR_2, settings.backupHour2 ?: -1)
        .putInt(AutoBackupSettings.KEY_BACKUP_MINUTE_2, settings.backupMinute2 ?: -1)
        .putString(AutoBackupSettings.KEY_BACKUP_PASSWORD, settings.backupPassword)
        .putBoolean(AutoBackupSettings.KEY_BACKUP_ON_KEY_CHANGE, settings.backupOnKeyChange)
        .putBoolean(AutoBackupSettings.KEY_DAILY_SALES_REPORT, settings.dailySalesReport)
        .putString(
            AutoBackupSettings.KEY_ENTRIES,
            encodeBackupEntries(settings.entries.map { it.trimmed() }),
        )
        .apply()
}
