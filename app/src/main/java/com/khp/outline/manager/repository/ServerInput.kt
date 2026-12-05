package com.khp.outline.manager.repository

import org.json.JSONObject

/** A Management API URL pasted by the user, optionally with a cert fingerprint. */
data class ParsedServerInput(val apiUrl: String, val certSha256: String?)

/**
 * Pure parsing of what the user pastes into Add server. Kept separate from
 * the repository so it can be unit-tested without a database.
 *
 * The installer prints the bare URL on one line and the JSON on the next, so
 * users often paste both lines (or the JSON with a label / trailing text).
 * The parser recovers the apiUrl from any of those shapes instead of failing
 * with a bare "something went wrong".
 */
object ServerInput {

    fun parse(rawInput: String): ParsedServerInput? {
        val input = rawInput.trim()
        if (input.isEmpty()) return null
        if (input.startsWith("ss://")) return null // a key link is not a server
        // A JSON object anywhere in the paste (installer JSON, possibly with
        // a label before it, a bare URL on the line above, or trailing text).
        val jsonStart = input.indexOf('{')
        if (jsonStart >= 0) {
            val jsonEnd = input.lastIndexOf('}')
            if (jsonEnd > jsonStart) {
                try {
                    val json = JSONObject(input.substring(jsonStart, jsonEnd + 1))
                    val apiUrl = json.optString("apiUrl", "").trim()
                    if (apiUrl.isNotEmpty()) {
                        return ParsedServerInput(
                            apiUrl,
                            json.optString("certSha256", "").ifEmpty { null },
                        )
                    }
                } catch (_: Exception) {
                    // Fall through to the line scan below.
                }
            }
        }
        // Otherwise take the first line that looks like an API URL.
        for (line in input.lines()) {
            val t = line.trim()
            if (t.startsWith("https://")) return ParsedServerInput(t, null)
        }
        return ParsedServerInput(input, null)
    }

    fun isPlausibleApiUrl(apiUrl: String): Boolean {
        if (!apiUrl.startsWith("https://")) return false
        val rest = apiUrl.removePrefix("https://")
        // host:port/secret — needs a port and a secret path segment
        val slash = rest.indexOf('/')
        if (slash <= 0) return false
        val hostPort = rest.substring(0, slash)
        val secret = rest.substring(slash + 1)
        if (secret.isBlank() || !hostPort.contains(':')) return false
        return true
    }
}
