package com.khp.outline.manager.domain

import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Base64 as JavaBase64
import java.util.Calendar

/**
 * Shadowsocks `ss://` link parsing, building and host rewriting.
 *
 * Outline's accessUrl is a SIP002 URI:
 *   ss://<base64url(method:password)>@<host>:<port>/?outline=1#<name>
 * Only `method:password` is Base64-encoded; host and port stay in plain text.
 * A legacy variant encodes the whole `method:password@host:port` string.
 * This parser accepts both; the generator always emits SIP002.
 */
data class ParsedSsLink(
    val method: String,
    val password: String,
    val host: String,
    val port: Int,
    val query: String, // includes leading '?' or empty
    val tag: String, // URL-decoded fragment, may be empty
)

object SsLink {

    private val SIP002_REGEX =
        Regex("""^ss://([^@/]+)@(\[[^\]]+\]|[^:/?#]+)(?::(\d+))?([^#]*)(?:#(.*))?$""")

    fun parse(url: String): ParsedSsLink? {
        val trimmed = url.trim()
        if (!trimmed.startsWith("ss://")) return null
        // SIP002 form: ss://<b64(method:password)>@host:port...
        SIP002_REGEX.matchEntire(trimmed)?.let { m ->
            val userInfo = decodeB64Url(m.groupValues[1]) ?: return null
            val colon = userInfo.indexOf(':')
            if (colon <= 0) return null
            val method = userInfo.substring(0, colon)
            val password = userInfo.substring(colon + 1)
            val host = m.groupValues[2]
            val port = m.groupValues[3].toIntOrNull() ?: return null
            val query = m.groupValues[4]
            val tag = m.groupValues[5].let {
                if (it.isEmpty()) "" else runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
            }
            return ParsedSsLink(method, password, host, port, query, tag)
        }
        // Legacy form: ss://<b64(method:password@host:port)>#tag
        val body = trimmed.removePrefix("ss://").substringBefore('#')
        val decoded = decodeB64Url(body) ?: return null
        val at = decoded.lastIndexOf('@')
        if (at <= 0) return null
        val userInfo = decoded.substring(0, at)
        val hostPort = decoded.substring(at + 1)
        val colon = userInfo.indexOf(':')
        if (colon <= 0) return null
        val host = hostPort.substringBefore(':')
        val port = hostPort.substringAfter(':', "").toIntOrNull() ?: return null
        if (host.isEmpty()) return null
        val tag = trimmed.substringAfter('#', "").let {
            if (it.isEmpty()) "" else runCatching { URLDecoder.decode(it, "UTF-8") }.getOrDefault(it)
        }
        return ParsedSsLink(
            method = userInfo.substring(0, colon),
            password = userInfo.substring(colon + 1),
            host = host,
            port = port,
            query = "",
            tag = tag,
        )
    }

    /** Build a SIP002 link from parts. */
    fun build(method: String, password: String, host: String, port: Int, query: String = "", tag: String = ""): String {
        val userInfo = encodeB64Url("$method:$password")
        val sb = StringBuilder("ss://").append(userInfo).append('@').append(host).append(':').append(port)
        if (query.isNotEmpty()) sb.append(query)
        if (tag.isNotEmpty()) {
            sb.append('#').append(URLEncoder.encode(tag, "UTF-8").replace("+", "%20"))
        }
        return sb.toString()
    }

    /**
     * Replace only the host of an ss:// link with [domain].
     * Returns the original link untouched when [domain] is blank or the link
     * cannot be parsed. Port, query and fragment are preserved.
     */
    fun rewriteHost(accessUrl: String, domain: String?): String {
        val d = domain?.trim().orEmpty()
        if (d.isEmpty()) return accessUrl
        val parsed = parse(accessUrl) ?: return accessUrl
        if (parsed.host.equals(d, ignoreCase = true)) return accessUrl
        return build(parsed.method, parsed.password, d, parsed.port, parsed.query, parsed.tag)
    }

    /**
     * v1.0.7: the share link with the `#Name_Exp_D_M_YYYY` tag, e.g.
     * `.../?outline=1#KoHein_Exp_9_1_2027`. Day/month are NEVER zero-padded.
     * The stored accessUrl stays verbatim — the tag is computed at
     * display/copy time from [name] + [expiresAtEpochMs]; no expiry means a
     * plain `#Name` tag. Reuses [build] so the encoding matches; an
     * unparsable link is returned untouched.
     */
    fun taggedShareUrl(accessUrl: String, name: String, expiresAtEpochMs: Long?): String {
        val parsed = parse(accessUrl) ?: return accessUrl
        return build(
            parsed.method,
            parsed.password,
            parsed.host,
            parsed.port,
            parsed.query,
            displayName(name, expiresAtEpochMs),
        )
    }

    /**
     * v1.0.7: key-list display name — `Name_Exp_D_M_YYYY` (same text as the
     * share-link tag, without '#'). No expiry -> the plain name.
     *
     * The stored expiry is night 12:00 of the last valid day (midnight
     * ENDING that day), so a 00:00 epoch shows the PREVIOUS day: an expiry
     * of 10 Jan 00:00 displays as `9_1_2027`. A non-midnight epoch (keys
     * made before v1.0.7, issue-time rule) shows its own date.
     */
    fun displayName(name: String, expiresAtEpochMs: Long?): String {
        if (expiresAtEpochMs == null) return name
        val cal = Calendar.getInstance().apply { timeInMillis = expiresAtEpochMs }
        val isMidnight = cal.get(Calendar.HOUR_OF_DAY) == 0 &&
            cal.get(Calendar.MINUTE) == 0 &&
            cal.get(Calendar.SECOND) == 0 &&
            cal.get(Calendar.MILLISECOND) == 0
        if (isMidnight) cal.add(Calendar.DAY_OF_MONTH, -1)
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = cal.get(Calendar.MONTH) + 1
        val year = cal.get(Calendar.YEAR)
        return "${name}_Exp_${day}_${month}_$year"
    }

    /**
     * v1.0.16 (item 9): the key-list display name under the Exp toggle.
     * ON (default) shows the `_Exp_D_M_YYYY` suffix, OFF the plain name.
     * The share-link tag ([taggedShareUrl]) always keeps the suffix —
     * only the LIST name toggles, never a copied link.
     */
    fun displayName(name: String, expiresAtEpochMs: Long?, showExpSuffix: Boolean): String =
        if (showExpSuffix) displayName(name, expiresAtEpochMs) else name

    /**
     * Does a pasted link / search query identify the same key as [accessUrl]?
     * Matches on exact (normalised) link equality, or on method + password + port.
     * The password is compared in memory only and never stored.
     */
    fun matchesLink(query: String, accessUrl: String): Boolean {
        val q = query.trim()
        if (q.isEmpty()) return false
        if (q == accessUrl) return true
        val a = parse(q) ?: return false
        val b = parse(accessUrl) ?: return false
        return a.method == b.method && a.password == b.password && a.port == b.port
    }

    private fun decodeB64Url(input: String): String? {
        val padded = input.padB64()
        return runCatching {
            val bytes = JavaBase64.getUrlDecoder().decode(padded)
            String(bytes, Charsets.UTF_8)
        }.getOrNull()
    }

    private fun encodeB64Url(input: String): String {
        return JavaBase64.getUrlEncoder().withoutPadding()
            .encodeToString(input.toByteArray(Charsets.UTF_8))
    }

    private fun String.padB64(): String {
        val rem = length % 4
        return if (rem == 0) this else this + "=".repeat(4 - rem)
    }
}
