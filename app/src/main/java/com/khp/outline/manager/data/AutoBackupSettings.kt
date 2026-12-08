package com.khp.outline.manager.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * v1.0.7: daily auto-backup settings — entered once by the user in
 * Settings (toggle + bot token + 2 chat IDs + Backup now button).
 *
 * The bot token IS a secret (it can send as the backup bot), so it lives
 * in EncryptedSharedPreferences backed by the Android Keystore — the same
 * pattern as [SecureStore] — NOT in plain prefs, never hardcoded, never
 * logged. The enabled flag and chat IDs share the same encrypted store
 * for simplicity.
 *
 * The UI wave reads/writes these through [loadAutoBackupSettings] /
 * [saveAutoBackupSettings] and (un)schedules the worker with
 * [com.khp.outline.manager.worker.scheduleAutoBackup] /
 * [com.khp.outline.manager.worker.cancelAutoBackup].
 */
data class AutoBackupSettings(
    val enabled: Boolean = false,
    val botToken: String = "",
    val chatId1: String = "",
    val chatId2: String = "",
) {
    companion object {
        /** Encrypted prefs file name. */
        const val PREFS_NAME = "khp_auto_backup_secure"

        /** Storage keys (stable — do not rename; the worker reads them). */
        const val KEY_ENABLED = "auto_backup_enabled"
        const val KEY_BOT_TOKEN = "auto_backup_bot_token"
        const val KEY_CHAT_ID_1 = "auto_backup_chat_id_1"
        const val KEY_CHAT_ID_2 = "auto_backup_chat_id_2"
    }

    /** Non-blank chat IDs, in send order. */
    fun targetChats(): List<String> =
        listOf(chatId1.trim(), chatId2.trim()).filter { it.isNotEmpty() }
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
    return AutoBackupSettings(
        enabled = prefs.getBoolean(AutoBackupSettings.KEY_ENABLED, false),
        botToken = prefs.getString(AutoBackupSettings.KEY_BOT_TOKEN, "").orEmpty(),
        chatId1 = prefs.getString(AutoBackupSettings.KEY_CHAT_ID_1, "").orEmpty(),
        chatId2 = prefs.getString(AutoBackupSettings.KEY_CHAT_ID_2, "").orEmpty(),
    )
}

fun saveAutoBackupSettings(context: Context, settings: AutoBackupSettings) {
    autoBackupPrefs(context).edit()
        .putBoolean(AutoBackupSettings.KEY_ENABLED, settings.enabled)
        .putString(AutoBackupSettings.KEY_BOT_TOKEN, settings.botToken.trim())
        .putString(AutoBackupSettings.KEY_CHAT_ID_1, settings.chatId1.trim())
        .putString(AutoBackupSettings.KEY_CHAT_ID_2, settings.chatId2.trim())
        .apply()
}
