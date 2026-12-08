package com.khp.outline.manager

import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.SsLink
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SsLinkTest {

    // SIP002 example from the official Dynamic Access Keys doc.
    private val sip002 =
        "ss://Y2hhY2hhMjAtaWV0Zi1wb2x5MTMwNTpleGFtcGxl@outline-server.example.com:8388/?outline=1"
    private val withTag = "$sip002#Alice"

    @Test
    fun parseSip002() {
        val p = SsLink.parse(sip002)!!
        assertEquals("chacha20-ietf-poly1305", p.method)
        assertEquals("example", p.password)
        assertEquals("outline-server.example.com", p.host)
        assertEquals(8388, p.port)
        assertEquals("/?outline=1", p.query)
        assertEquals("", p.tag)
    }

    @Test
    fun parseSip002WithTag() {
        val p = SsLink.parse(withTag)!!
        assertEquals("Alice", p.tag)
        assertEquals(8388, p.port)
    }

    @Test
    fun parseLegacyWholeStringBase64() {
        // Legacy form: the whole method:password@host:port is Base64-encoded.
        val raw = "chacha20-ietf-poly1305:secret@1.2.3.4:443"
        val b64 = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString(raw.toByteArray(Charsets.UTF_8))
        val p = SsLink.parse("ss://$b64#Bob")!!
        assertEquals("chacha20-ietf-poly1305", p.method)
        assertEquals("secret", p.password)
        assertEquals("1.2.3.4", p.host)
        assertEquals(443, p.port)
        assertEquals("Bob", p.tag)
    }

    @Test
    fun parseGarbageReturnsNull() {
        assertNull(SsLink.parse("https://example.com"))
        assertNull(SsLink.parse("ss://not-base64-!!!"))
        assertNull(SsLink.parse(""))
    }

    @Test
    fun rewriteHostReplacesIpWithDomain() {
        val rewritten = SsLink.rewriteHost(withTag, "sg.example.com")
        assertEquals(
            "ss://Y2hhY2hhMjAtaWV0Zi1wb2x5MTMwNTpleGFtcGxl@sg.example.com:8388/?outline=1#Alice",
            rewritten,
        )
        // Password (userinfo) untouched, port and query preserved.
        val p = SsLink.parse(rewritten)!!
        assertEquals("example", p.password)
        assertEquals(8388, p.port)
        assertEquals("/?outline=1", p.query)
    }

    @Test
    fun rewriteHostBlankDomainReturnsOriginal() {
        assertEquals(withTag, SsLink.rewriteHost(withTag, null))
        assertEquals(withTag, SsLink.rewriteHost(withTag, "  "))
    }

    @Test
    fun rewriteHostSameDomainReturnsOriginal() {
        assertEquals(sip002, SsLink.rewriteHost(sip002, "outline-server.example.com"))
    }

    @Test
    fun rewriteHostUnparsableReturnsOriginal() {
        assertEquals("ss://garbage", SsLink.rewriteHost("ss://garbage", "example.com"))
    }

    @Test
    fun buildRoundTrip() {
        val built = SsLink.build("chacha20-ietf-poly1305", "pw123", "10.0.0.1", 1080, "/?outline=1", "Key 1")
        val p = SsLink.parse(built)!!
        assertEquals("chacha20-ietf-poly1305", p.method)
        assertEquals("pw123", p.password)
        assertEquals("10.0.0.1", p.host)
        assertEquals(1080, p.port)
        assertEquals("Key 1", p.tag)
        assertTrue(built.startsWith("ss://"))
        // Host stays in plain text after '@'.
        assertTrue(built.contains("@10.0.0.1:1080"))
    }

    @Test
    fun matchesLinkByPasswordAndPort() {
        val otherHost = SsLink.rewriteHost(withTag, "new.example.com")
        assertTrue(SsLink.matchesLink(withTag, otherHost))
        assertTrue(SsLink.matchesLink(otherHost, withTag))
        assertTrue(SsLink.matchesLink(withTag, withTag))
    }

    @Test
    fun matchesLinkRejectsDifferentKey() {
        val other = SsLink.build("chacha20-ietf-poly1305", "different", "outline-server.example.com", 8388)
        assertFalse(SsLink.matchesLink(withTag, other))
        assertFalse(SsLink.matchesLink("not a link", withTag))
    }

    // ---------- v1.0.7: #Name_Exp_D_M_YYYY tag ----------

    /** 9 Jan 2027 night 12:00 = 10 Jan 2027 00:00 (the stored expiry). */
    private val expiryNight12Jan9 = ExpiryInput.night12(ExpiryInput.parseDateDdMmYyyy("09/01/2027")!!)

    @Test
    fun taggedShareUrlAddsExpTag() {
        val tagged = SsLink.taggedShareUrl(sip002, "KoHein", expiryNight12Jan9)
        assertEquals("$sip002#KoHein_Exp_9_1_2027", tagged)
        val p = SsLink.parse(tagged)!!
        assertEquals("KoHein_Exp_9_1_2027", p.tag)
        // Method, password, host, port, query unchanged.
        assertEquals("example", p.password)
        assertEquals("outline-server.example.com", p.host)
        assertEquals(8388, p.port)
        assertEquals("/?outline=1", p.query)
    }

    @Test
    fun taggedShareUrlNeverZeroPadsDayOrMonth() {
        // 5 Feb 2027 night 12:00 -> '5_2_2027', never '05_02_2027'.
        val expiry = ExpiryInput.night12(ExpiryInput.parseDateDdMmYyyy("05/02/2027")!!)
        assertEquals("$sip002#KoHein_Exp_5_2_2027", SsLink.taggedShareUrl(sip002, "KoHein", expiry))
    }

    @Test
    fun taggedShareUrlWithoutExpiryIsPlainName() {
        assertEquals("$sip002#KoHein", SsLink.taggedShareUrl(sip002, "KoHein", null))
    }

    @Test
    fun taggedShareUrlReplacesExistingTag() {
        assertEquals(
            "$sip002#KoHein_Exp_9_1_2027",
            SsLink.taggedShareUrl(withTag, "KoHein", expiryNight12Jan9),
        )
    }

    @Test
    fun taggedShareUrlLeavesStoredUrlUntouched() {
        val original = sip002
        SsLink.taggedShareUrl(original, "KoHein", expiryNight12Jan9)
        assertEquals(sip002, original)
    }

    @Test
    fun taggedShareUrlUnparsableReturnsOriginal() {
        assertEquals("ss://garbage", SsLink.taggedShareUrl("ss://garbage", "KoHein", expiryNight12Jan9))
    }

    @Test
    fun displayNameShowsExpTag() {
        assertEquals("KoHein_Exp_9_1_2027", SsLink.displayName("KoHein", expiryNight12Jan9))
        assertEquals("Aung_Exp_9_1_2027", SsLink.displayName("Aung", expiryNight12Jan9))
    }

    @Test
    fun displayNameWithoutExpiryIsPlainName() {
        assertEquals("KoHein", SsLink.displayName("KoHein", null))
    }

    @Test
    fun displayNameNonMidnightExpiryShowsItsOwnDate() {
        // Pre-v1.0.7 issue-time expiry (9 Jan 14:26) shows 9_1_2027 as-is.
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = ExpiryInput.parseDateDdMmYyyy("09/01/2027")!!
            set(java.util.Calendar.HOUR_OF_DAY, 14)
            set(java.util.Calendar.MINUTE, 26)
        }
        assertEquals("KoHein_Exp_9_1_2027", SsLink.displayName("KoHein", cal.timeInMillis))
    }
}
