package com.khp.outline.manager

import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.api.CertTrust
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.api.TrustMode
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.security.KeyStore
import java.security.SecureRandom
import java.security.cert.X509Certificate
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLException

/**
 * Reproduction test (v1.0.1): the real [OutlineApi] client against a REAL local
 * HTTPS server presenting a self-signed certificate, shadowbox-style.
 *
 * v1.0.0's unit tests only ever used plain-HTTP MockWebServer, so the real TLS
 * path (custom SSLContext + TrustManager + hostnameVerifier) was never
 * exercised. On a real phone, Add server failed with error_generic in ALL
 * trust modes (JSON paste = PinSha256, bare URL + trust toggle = TrustAll,
 * bare URL + toggle off = SystemTrust) even though the server was up and
 * Chrome reached it fine — so the exception is NOT a TLS trust failure and
 * NOT an IOException. These tests pin down the exact exception per mode.
 *
 * The server presents a throwaway self-signed certificate (CN=localhost,
 * SAN localhost + 127.0.0.1) stored as a PKCS12 keystore in the test
 * resources (tls-test.p12, password "test123"). It is generated only for
 * these tests and is never a real credential.
 */
class TlsApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: OutlineApi
    private lateinit var base: String
    private lateinit var cert: X509Certificate

    @Before
    fun setUp() {
        val ks = KeyStore.getInstance("PKCS12")
        javaClass.classLoader!!.getResourceAsStream("tls-test.p12").use { stream ->
            ks.load(stream, "test123".toCharArray())
        }
        cert = ks.getCertificate("test") as X509Certificate
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, "test123".toCharArray())
        val serverCtx = SSLContext.getInstance("TLS")
        serverCtx.init(kmf.keyManagers, null, SecureRandom())

        server = MockWebServer()
        server.useHttps(serverCtx.socketFactory, false)
        server.start()
        api = OutlineApi()
        base = server.url("/SECRET").toString().trimEnd('/')
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    /** Shadowbox-style /server body, as the real Outline server returns it. */
    private fun enqueueServerInfo() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"name":"Test Server","serverId":"test-id-1","metricsEnabled":true,"createdTimestampMs":1700000000000,"version":"1.9.0","portForNewAccessKeys":12345,"hostnameForAccessKeys":"localhost"}""",
            ),
        )
    }

    /**
     * Runs [block], prints the exact exception, and rethrows it for the test.
     * v1.0.2: the API methods are suspend functions, so the block runs in
     * runBlocking here (the test thread stands in for the caller).
     */
    private fun <T> runAndReport(label: String, block: suspend () -> T): T {
        return try {
            val result = runBlocking { block() }
            println("TLS-TEST [$label] OK: $result")
            result
        } catch (e: Throwable) {
            println("TLS-TEST [$label] THREW ${e.javaClass.name}: ${e.message}")
            throw e
        }
    }

    @Test
    fun trustAllAgainstRealTls() {
        enqueueServerInfo()
        val info = runAndReport("TrustAll getServer") { api.getServer(base, TrustMode.TrustAll) }
        assertEquals("Test Server", info.name)
        assertEquals("test-id-1", info.serverId)
        assertEquals("/SECRET/server", server.takeRequest().path)
    }

    @Test
    fun pinCorrectAgainstRealTls() {
        enqueueServerInfo()
        val fingerprint = CertTrust.sha256Hex(cert)
        println("TLS-TEST [pin] fingerprint=$fingerprint")
        val info = runAndReport("PinSha256-correct getServer") {
            api.getServer(base, TrustMode.PinSha256(fingerprint))
        }
        assertEquals("Test Server", info.name)
    }

    @Test
    fun pinWrongAgainstRealTls() {
        enqueueServerInfo()
        try {
            runAndReport("PinSha256-wrong getServer") {
                api.getServer(base, TrustMode.PinSha256("00".repeat(32)))
            }
            fail("wrong fingerprint must fail the handshake")
        } catch (e: Exception) {
            println("TLS-TEST [pin-wrong] classified as ${api.classifyError(e)}")
            assertTrue("wrong pin must surface as a TLS error, got ${e.javaClass.name}", e is SSLException)
            assertEquals(ApiError.Certificate, api.classifyError(e))
        }
    }

    @Test
    fun systemTrustRejectsSelfSigned() {
        enqueueServerInfo()
        try {
            runAndReport("SystemTrust getServer") { api.getServer(base, TrustMode.SystemTrust) }
            fail("system trust must reject a self-signed cert")
        } catch (e: Exception) {
            println("TLS-TEST [system] classified as ${api.classifyError(e)}")
            assertTrue("system trust failure must be an SSLException, got ${e.javaClass.name}", e is SSLException)
            assertEquals(ApiError.Certificate, api.classifyError(e))
        }
    }

    @Test
    fun trustAllCanListKeysOverRealTls() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"accessKeys":[{"id":"0","name":"Key 1","accessUrl":"ss://abc@127.0.0.1:12345/?outline=1#Key%201"}]}""",
            ),
        )
        val keys = runAndReport("TrustAll getKeys") { api.getKeys(base, TrustMode.TrustAll) }
        assertEquals(1, keys.size)
        assertEquals("Key 1", keys[0].name)
    }
}
