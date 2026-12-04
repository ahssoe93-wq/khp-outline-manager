package com.khp.outline.manager.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup export/import (JSON). The file contains Management API URLs, which
 * are full admin credentials — the UI warns the user before export and the
 * README repeats the warning. Plaintext export is the v1 scope (per SPEC);
 * password-encrypted export is a planned follow-up.
 *
 * Format:
 * {
 *   "version": 1,
 *   "servers": [
 *     { "name": "…", "apiUrl": "https://…", "trustSelfSigned": true,
 *       "certSha256": "…" | null, "shareDomain": "…" | null,
 *       "keys": [ { "id": "0", "expiresAtEpochMs": 123 | null } ] }
 *   ]
 * }
 * Only per-key *local* metadata (expiry) is backed up; key names/limits live
 * on the server and come back on refresh.
 */
object BackupCodec {

    data class BackupServer(
        val name: String,
        val apiUrl: String,
        val trustSelfSigned: Boolean,
        val certSha256: String?,
        val shareDomain: String?,
        val keyExpiries: Map<String, Long?>,
    )

    fun export(servers: List<BackupServer>): String {
        val root = JSONObject()
        root.put("version", 1)
        val arr = JSONArray()
        for (s in servers) {
            val o = JSONObject()
            o.put("name", s.name)
            o.put("apiUrl", s.apiUrl)
            o.put("trustSelfSigned", s.trustSelfSigned)
            if (s.certSha256 != null) o.put("certSha256", s.certSha256)
            if (s.shareDomain != null) o.put("shareDomain", s.shareDomain)
            val keys = JSONArray()
            for ((id, expiry) in s.keyExpiries) {
                val k = JSONObject()
                k.put("id", id)
                if (expiry != null) k.put("expiresAtEpochMs", expiry)
                keys.put(k)
            }
            o.put("keys", keys)
            arr.put(o)
        }
        root.put("servers", arr)
        return root.toString(2)
    }

    /** Returns null when the text is not a backup we understand. */
    fun import(text: String): List<BackupServer>? {
        return try {
            val root = JSONObject(text)
            if (root.optInt("version", 0) != 1) return null
            val arr = root.optJSONArray("servers") ?: return emptyList()
            val out = mutableListOf<BackupServer>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val apiUrl = o.optString("apiUrl", "").trim()
                if (apiUrl.isEmpty()) continue
                val expiries = mutableMapOf<String, Long?>()
                val keys = o.optJSONArray("keys")
                if (keys != null) {
                    for (j in 0 until keys.length()) {
                        val k = keys.getJSONObject(j)
                        val id = k.optString("id", "")
                        if (id.isEmpty()) continue
                        expiries[id] = if (k.has("expiresAtEpochMs") && !k.isNull("expiresAtEpochMs")) {
                            k.optLong("expiresAtEpochMs")
                        } else {
                            null
                        }
                    }
                }
                out += BackupServer(
                    name = o.optString("name", ""),
                    apiUrl = apiUrl,
                    trustSelfSigned = o.optBoolean("trustSelfSigned", false),
                    certSha256 = o.optString("certSha256", "").ifEmpty { null },
                    shareDomain = o.optString("shareDomain", "").ifEmpty { null },
                    keyExpiries = expiries,
                )
            }
            out
        } catch (e: Exception) {
            null
        }
    }
}
