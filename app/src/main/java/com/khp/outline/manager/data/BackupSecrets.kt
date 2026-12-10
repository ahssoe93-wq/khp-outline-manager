package com.khp.outline.manager.data

import org.json.JSONObject
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * v1.0.18 (item 3): bot tokens + chat IDs inside the backup file,
 * locked with a user-chosen password.
 *
 * The backup file goes to Telegram (and the user may forward it), so
 * the bot entries are never written in plain text — they are encrypted
 * with a key derived from the password (PBKDF2-HMAC-SHA256, 100k
 * iterations) under AES-256-GCM. The password itself is NEVER stored
 * in the file. Restore asks for the password; a forgotten password
 * means the tokens cannot be recovered from the file (the user just
 * re-enters them in Settings) — the keys and sales still restore.
 *
 * Pure / unit-testable: only javax.crypto + org.json, no Android
 * classes. Hex encoding (not Base64) so the code runs on plain JVM
 * unit tests AND on minSdk 24 devices (java.util.Base64 needs API 26).
 */
object BackupSecrets {

    private const val VERSION = 1
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    /** One encrypted blob, as stored in the backup file's `backupSecrets` object. */
    data class Encrypted(
        val version: Int = VERSION,
        val saltHex: String,
        val ivHex: String,
        val dataHex: String,
    ) {
        fun toJson(): String = JSONObject().apply {
            put("v", version)
            put("salt", saltHex)
            put("iv", ivHex)
            put("data", dataHex)
        }.toString()

        companion object {
            fun fromJson(json: String): Encrypted? {
                return try {
                    val o = JSONObject(json)
                    if (o.optInt("v", 0) != VERSION) return null
                    Encrypted(
                        version = VERSION,
                        saltHex = o.getString("salt"),
                        ivHex = o.getString("iv"),
                        dataHex = o.getString("data"),
                    )
                } catch (e: Exception) {
                    null
                }
            }
        }
    }

    /** Encrypt [plaintext] (the entries JSON) under [password]. */
    fun encrypt(password: String, plaintext: String): Encrypted {
        val salt = ByteArray(SALT_BYTES).also { SecureRandom().nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val data = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        return Encrypted(
            saltHex = bytesToHex(salt),
            ivHex = bytesToHex(iv),
            dataHex = bytesToHex(data),
        )
    }

    /**
     * Decrypt [encrypted] under [password]. Returns null when the
     * password is wrong or the blob is damaged — a wrong password
     * fails the GCM tag check, it never returns garbage.
     */
    fun decrypt(password: String, encrypted: Encrypted): String? {
        return try {
            val salt = hexToBytes(encrypted.saltHex) ?: return null
            val iv = hexToBytes(encrypted.ivHex) ?: return null
            val data = hexToBytes(encrypted.dataHex) ?: return null
            val key = deriveKey(password, salt)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(data).toString(Charsets.UTF_8)
        } catch (e: Exception) {
            null
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }

    fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    fun hexToBytes(hex: String): ByteArray? {
        if (hex.length % 2 != 0) return null
        return try {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (e: Exception) {
            null
        }
    }
}

/**
 * v1.0.18 (item 3): build the encrypted secrets blob for a backup
 * export from [settings], or null when there is nothing to lock —
 * no backup password set, or no complete bot entry to protect.
 * Pure / unit-testable.
 */
fun encryptedBackupSecretsFor(settings: AutoBackupSettings): BackupSecrets.Encrypted? {
    val password = settings.backupPassword
    if (password.isBlank()) return null
    val targets = settings.sendTargets()
    if (targets.isEmpty()) return null
    return BackupSecrets.encrypt(password, encodeBackupEntries(targets))
}

/**
 * v1.0.18 (item 3): unlock a backup file's secrets blob under
 * [password]. Returns the recovered bot entries, or null when the
 * password is wrong / the blob is damaged / the content is not
 * entries JSON.
 */
fun decryptBackupSecrets(
    password: String,
    encrypted: BackupSecrets.Encrypted,
): List<AutoBackupEntry>? {
    val json = BackupSecrets.decrypt(password, encrypted) ?: return null
    val entries = decodeBackupEntries(json)
    return entries.ifEmpty { null }
}
