package com.khp.outline.manager

import com.khp.outline.manager.repository.ServerInput
import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Paste-robustness: the install script prints the bare URL on one line and
 * the JSON on the next. A user copying both lines (or the JSON with extra
 * terminal text) must not get a bare "something went wrong".
 * Uses only locally generated fake secrets — never a real user secret.
 */
class PasteRobustnessTest {

    private val domain = "sg-telegram-khp25-viber-09773510813.premiumx.giize.com"
    private val secret = "W_xkPwhHRfpptORRVxxHyA"
    private val apiUrl = "https://$domain:8443/$secret"
    private val json = """{"apiUrl": "$apiUrl", "certSha256": "${"ab".repeat(32)}"}"""

    @Test
    fun bareUrlPlusJsonLines() {
        val parsed = ServerInput.parse("$apiUrl\n$json")
        println("PASTE-TEST [url+json lines] parsed=$parsed")
        assertEquals(apiUrl, parsed?.apiUrl)
        assertTrue(ServerInput.isPlausibleApiUrl(parsed!!.apiUrl))
        // The recovered URL must build cleanly for OkHttp.
        Request.Builder().url(parsed.apiUrl.trim().trimEnd('/') + "/server").get().build()
    }

    @Test
    fun jsonWithTrailingText() {
        val parsed = ServerInput.parse("$json\nCopied from Termius")
        println("PASTE-TEST [json+trailing] parsed=$parsed")
        assertEquals(apiUrl, parsed?.apiUrl)
    }

    @Test
    fun jsonWithLeadingLabel() {
        val parsed = ServerInput.parse("API: $json")
        println("PASTE-TEST [label+json] parsed=$parsed")
        assertEquals(apiUrl, parsed?.apiUrl)
    }

    @Test
    fun cleanInputsStillWork() {
        assertEquals(apiUrl, ServerInput.parse(apiUrl)?.apiUrl)
        assertEquals(apiUrl, ServerInput.parse(json)?.apiUrl)
        assertEquals("ab".repeat(32), ServerInput.parse(json)?.certSha256)
        assertTrue(ServerInput.isPlausibleApiUrl(apiUrl))
        println("PASTE-TEST [clean] OK")
    }
}
