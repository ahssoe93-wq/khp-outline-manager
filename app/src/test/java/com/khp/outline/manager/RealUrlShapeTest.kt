package com.khp.outline.manager

import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.api.TrustMode
import com.khp.outline.manager.repository.OutlineRepository
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Reproduce the v1.0.0 Add-server failure using the REAL URL shape the user
 * pasted (long hyphenated Dynu domain + port 8443 + shadowbox secret), with
 * only locally generated fake secrets. No real user secret is used here.
 */
class RealUrlShapeTest {

    private val domain = "sg-telegram-khp25-viber-09773510813.premiumx.giize.com"
    private val fakeSecrets = listOf(
        "W_xkPwhHRfpptORRVxxHyA",          // base64url, 22 chars
        "Ab3dEfGhIjKlMnOpQrStUv",          // alphanumeric
        "aB1+cD2/eF3=gH4iJ5kL6",           // standard base64 chars + / =
        "x".repeat(32),
    )

    @Test
    fun urlBuildsForAllSecretShapes() {
        for (secret in fakeSecrets) {
            val apiUrl = "https://$domain:8443/$secret"
            val full = apiUrl.trim().trimEnd('/') + "/server"
            try {
                val req = Request.Builder().url(full).get().build()
                println("URL-TEST OK secret=[$secret] -> ${req.url}")
            } catch (e: Exception) {
                println("URL-TEST THREW secret=[$secret] ${e.javaClass.name}: ${e.message}")
                fail("URL build failed for secret [$secret]: $e")
            }
        }
    }

    @Test
    fun parseAndPlausibleForRealShape() {
        for (secret in fakeSecrets) {
            val apiUrl = "https://$domain:8443/$secret"
            val parsed = com.khp.outline.manager.repository.ServerInput.parse(apiUrl)
            println("PARSE-TEST secret=[$secret] parsed=$parsed plausible=${parsed?.let { com.khp.outline.manager.repository.ServerInput.isPlausibleApiUrl(it.apiUrl) }}")
            assertTrue("parse failed for $secret", parsed != null)
            assertTrue("not plausible for $secret", com.khp.outline.manager.repository.ServerInput.isPlausibleApiUrl(parsed!!.apiUrl))
            // Installer JSON shape.
            val json = """{"apiUrl":"$apiUrl","certSha256":"${"ab".repeat(32)}"}"""
            val parsedJson = com.khp.outline.manager.repository.ServerInput.parse(json)
            println("PARSE-JSON-TEST secret=[$secret] parsed=$parsedJson")
            assertTrue("json parse failed for $secret", parsedJson != null)
            assertEquals(apiUrl, parsedJson!!.apiUrl)
            assertTrue(com.khp.outline.manager.repository.ServerInput.isPlausibleApiUrl(parsedJson.apiUrl))
        }
    }

    @Test
    fun getServerAgainstLocalhostWithRealDomainUrlShape() {
        // The request URL is built from the apiUrl string; only the host
        // differs in production. Verify getServer works when the apiUrl host
        // is a long domain-shaped string by pointing at a local TLS server
        // is NOT possible here (host would not resolve), so this test only
        // asserts the URL construction does not throw for the real shape.
        val apiUrl = "https://$domain:8443/${fakeSecrets[0]}"
        val full = apiUrl.trim().trimEnd('/') + "/server"
        val req = Request.Builder().url(full).get().build()
        assertEquals("sg-telegram-khp25-viber-09773510813.premiumx.giize.com", req.url.host)
        assertEquals(8443, req.url.port)
        println("HOST-TEST OK host=${req.url.host} port=${req.url.port} path=${req.url.encodedPath}")
    }
}
