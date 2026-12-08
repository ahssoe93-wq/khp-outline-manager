package com.khp.outline.manager.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Encrypted storage for Management API URLs.
 *
 * The URL *is* the admin credential (its secret path segment grants full
 * control of the server), so it must never sit in plain SharedPreferences,
 * in the Room database, in logs, or in a backup file in plaintext.
 * Backed by the Android Keystore via EncryptedSharedPreferences.
 */
class SecureStore(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        EncryptedSharedPreferences.create(
            context,
            "khp_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }

    fun putApiUrl(serverId: String, apiUrl: String) {
        prefs.edit().putString("api_url_$serverId", apiUrl).apply()
    }

    fun getApiUrl(serverId: String): String? = prefs.getString("api_url_$serverId", null)

    fun removeApiUrl(serverId: String) {
        prefs.edit().remove("api_url_$serverId").apply()
    }

    /** v1.0.4 App Lock: only the SHA-256 hash of the PIN is stored, never the PIN. */
    fun putPinHash(hash: String) {
        prefs.edit().putString("app_lock_pin_hash", hash).apply()
    }

    fun getPinHash(): String? = prefs.getString("app_lock_pin_hash", null)

    fun removePinHash() {
        prefs.edit().remove("app_lock_pin_hash").apply()
    }
}
