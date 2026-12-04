package com.khp.outline.manager.api

import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

/**
 * How to trust the Outline server's TLS certificate.
 *
 * Outline servers present a self-signed certificate, so the system trust
 * store rejects them by default. Per server the user picks one of:
 * - [SystemTrust]: default system trust (works only for a CA-signed cert).
 * - [TrustAll]: accept any certificate for this server (the "trust
 *   self-signed" toggle). Only ever used for a server the user added.
 * - [PinSha256]: accept only a certificate whose SHA-256 fingerprint matches
 *   the one printed by the official installer (TOFU pinning).
 */
sealed interface TrustMode {
    data object SystemTrust : TrustMode
    data object TrustAll : TrustMode
    data class PinSha256(val sha256Hex: String) : TrustMode
}

object CertTrust {

    /** Build an [SSLContext] + trust manager pair for the given mode. */
    fun sslContextFor(mode: TrustMode): Pair<SSLContext, X509TrustManager> {
        val trustManager: X509TrustManager = when (mode) {
            TrustMode.SystemTrust -> defaultTrustManager()
            TrustMode.TrustAll -> trustAllManager()
            is TrustMode.PinSha256 -> pinnedManager(mode.sha256Hex)
        }
        val context = SSLContext.getInstance("TLS")
        context.init(null, arrayOf<TrustManager>(trustManager), SecureRandom())
        return context to trustManager
    }

    fun sha256Hex(cert: X509Certificate): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun defaultTrustManager(): X509TrustManager {
        val factory = javax.net.ssl.TrustManagerFactory.getInstance(
            javax.net.ssl.TrustManagerFactory.getDefaultAlgorithm(),
        )
        factory.init(null as java.security.KeyStore?)
        return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
    }

    private fun trustAllManager(): X509TrustManager = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit
        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) = Unit
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun pinnedManager(expectedSha256Hex: String): X509TrustManager {
        val expected = expectedSha256Hex.lowercase().replace(":", "").replace(" ", "")
        return object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) = Unit

            override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
                if (chain.isEmpty()) throw CertificateException("Empty certificate chain")
                val actual = sha256Hex(chain[0]).lowercase()
                if (actual != expected) {
                    throw CertificateException(
                        "Certificate fingerprint does not match the pinned fingerprint",
                    )
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
    }
}
