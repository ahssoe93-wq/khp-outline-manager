package com.khp.outline.manager.data

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * v1.0.18 (item 4): read an APK's signing-certificate SHA-256.
 *
 * The installed app's certificate comes from PackageManager; a
 * downloaded APK file's from getPackageArchiveInfo. Both return the
 * first signer's certificate as lowercase hex, no colons — the same
 * shape as [com.khp.outline.manager.domain.AppUpdate.EXPECTED_RELEASE_CERT_SHA256],
 * so the comparison is a plain string compare. Null when the
 * certificate cannot be read (unknown — never warn on unknown).
 */
object ApkSignature {

    /** SHA-256 of the INSTALLED app's signing certificate, or null when unreadable. */
    fun installedCertSha256(context: Context): String? {
        return try {
            val pm = context.packageManager
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES,
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES,
                )
            }
            firstSignerCertSha256(info)
        } catch (e: Exception) {
            null
        }
    }

    /** SHA-256 of a downloaded APK FILE's signing certificate, or null when unreadable. */
    fun apkFileCertSha256(context: Context, apkFile: File): String? {
        return try {
            val info = context.packageManager.getPackageArchiveInfo(
                apkFile.absolutePath,
                PackageManager.GET_SIGNING_CERTIFICATES,
            ) ?: return null
            firstSignerCertSha256(info)
        } catch (e: Exception) {
            null
        }
    }

    private fun firstSignerCertSha256(
        info: android.content.pm.PackageInfo,
    ): String? {
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            @Suppress("DEPRECATION")
            info.signatures
        } ?: return null
        val first = signers.firstOrNull() ?: return null
        return sha256Hex(first.toByteArray())
    }

    /** Lowercase hex SHA-256, no colons. */
    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }
}
