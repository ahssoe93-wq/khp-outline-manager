package com.khp.outline.manager.domain

import java.security.MessageDigest

/**
 * App Lock (PIN), v1.0.4.
 *
 * The PIN is never stored in plain text: only its SHA-256 hash is kept
 * (inside EncryptedSharedPreferences, see SecureStore). Pure functions so
 * the hashing / verification is unit-testable on the JVM.
 */
object PinLock {
    /** A valid PIN is exactly 4 digits. */
    fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it.isDigit() }

    /** SHA-256 hex of the PIN. */
    fun hashPin(pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(pin.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** True when [pin] hashes to [hash]. */
    fun verifyPin(pin: String, hash: String): Boolean {
        if (!isValidPin(pin) || hash.isBlank()) return false
        return hashPin(pin) == hash
    }
}
