package com.khp.outline.manager.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * Backup format.
 *
 * v1 (1.0.2): servers + per-key local expiry only. Kept for import only —
 * it cannot restore keys if a server dies (no passwords).
 *
 * v2 (1.0.3): FULL backup — every server + every key with its Shadowsocks
 * password, data limit and local meta (expiry, credit, price, paid). Restore
 * recreates keys with the SAME passwords, so old customer links keep working.
 *
 * WARNING: a v2 file contains Management API URLs AND every key password.
 * Anyone holding the file has full control of the servers and keys. Keep it
 * private; never share it.
 */
object BackupCodec {

    data class BackupServer(
        val name: String,
        val apiUrl: String,
        val trustSelfSigned: Boolean,
        val certSha256: String?,
        val shareDomain: String?,
        val keyExpiries: Map<String, Long?> = emptyMap(),
    )

    /** v2: one key, fully restorable. Password must be non-blank. */
    data class FullBackupKey(
        val name: String,
        val password: String,
        val dataLimitBytes: Long?,
        val expiresAtEpochMs: Long?,
        val isCredit: Boolean,
        val priceKs: Long?,
        val paidAtEpochMs: Long?,
        /** v1.0.8: source server of a moved key (null = never moved). */
        val movedFromServer: String? = null,
    )

    /** v2: one server with its keys. */
    data class FullBackupServer(
        val name: String,
        val apiUrl: String,
        val trustSelfSigned: Boolean,
        val certSha256: String?,
        val shareDomain: String?,
        val keys: List<FullBackupKey>,
    )

    sealed interface BackupFile {
        data class V1(val servers: List<BackupServer>) : BackupFile
        data class V2(val servers: List<FullBackupServer>) : BackupFile
    }

    // ---------- v2 export ----------

    /**
     * v1.0.7: export exactly ONE server — a v2 file with a one-element
     * server list, same format as [exportFull]. One file per server, so
     * only the dead server is restored and the others stay untouched.
     * Thin wrapper; the restore loop already iterates file.servers, so a
     * one-server file imports cleanly.
     */
    fun exportSingleServer(server: FullBackupServer): String = exportFull(listOf(server))

    /** v1.0.7: `2026-12-09_21-00` — shared by backup filenames and TG captions. */
    fun backupTimestamp(timestampMs: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd_HH-mm", java.util.Locale.US)
            .format(java.util.Date(timestampMs))

    /**
     * v1.0.7: per-server backup filename, e.g.
     * `outline_SG-FREE_2026-12-09_21-00.json`. The server name is
     * sanitised for filenames (anything outside A–Z a–z 0–9 . _ - becomes
     * one `_`); a blank name falls back to `server`.
     */
    fun backupFileName(serverName: String, timestampMs: Long): String {
        val safe = serverName.trim().ifEmpty { "server" }
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.')
            .ifEmpty { "server" }
        return "outline_${safe}_${backupTimestamp(timestampMs)}.json"
    }

    fun exportFull(servers: List<FullBackupServer>): String {
        val arr = JSONArray()
        for (s in servers) {
            val keysArr = JSONArray()
            for (k in s.keys) {
                keysArr.put(JSONObject().apply {
                    put("name", k.name)
                    put("password", k.password)
                    if (k.dataLimitBytes != null) put("dataLimitBytes", k.dataLimitBytes)
                    if (k.expiresAtEpochMs != null) put("expiresAtEpochMs", k.expiresAtEpochMs)
                    put("isCredit", k.isCredit)
                    if (k.priceKs != null) put("priceKs", k.priceKs)
                    if (k.paidAtEpochMs != null) put("paidAtEpochMs", k.paidAtEpochMs)
                    if (k.movedFromServer != null) put("movedFromServer", k.movedFromServer)
                })
            }
            arr.put(JSONObject().apply {
                put("name", s.name)
                put("apiUrl", s.apiUrl)
                put("trustSelfSigned", s.trustSelfSigned)
                if (s.certSha256 != null) put("certSha256", s.certSha256)
                if (s.shareDomain != null) put("shareDomain", s.shareDomain)
                put("keys", keysArr)
            })
        }
        return JSONObject().apply {
            put("version", 2)
            put("servers", arr)
        }.toString(2)
    }

    // ---------- import (v1 and v2) ----------

    /** Parse a backup file. Returns null when the JSON is not a backup at all. */
    fun import(text: String): BackupFile? {
        val root = try {
            JSONObject(text)
        } catch (e: Exception) {
            return null
        }
        return when (root.optInt("version", 0)) {
            2 -> importV2(root)
            1 -> importV1(root)
            else -> null
        }
    }

    private fun importV1(root: JSONObject): BackupFile? {
        return try {
            val servers = mutableListOf<BackupServer>()
            val arr = root.getJSONArray("servers")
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
                servers += BackupServer(
                    name = o.optString("name", ""),
                    apiUrl = apiUrl,
                    trustSelfSigned = o.optBoolean("trustSelfSigned", false),
                    certSha256 = o.optString("certSha256", "").ifEmpty { null },
                    shareDomain = o.optString("shareDomain", "").ifEmpty { null },
                    keyExpiries = expiries,
                )
            }
            BackupFile.V1(servers)
        } catch (e: Exception) {
            null
        }
    }

    private fun importV2(root: JSONObject): BackupFile? {
        return try {
            val servers = mutableListOf<FullBackupServer>()
            val arr = root.getJSONArray("servers")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val keys = mutableListOf<FullBackupKey>()
                val keysArr = o.optJSONArray("keys") ?: JSONArray()
                for (j in 0 until keysArr.length()) {
                    val ko = keysArr.getJSONObject(j)
                    val password = ko.optString("password", "")
                    // A key without a password cannot be restored as-is; skip it
                    // rather than silently creating a different link.
                    if (password.isBlank()) continue
                    keys += FullBackupKey(
                        name = ko.getString("name"),
                        password = password,
                        dataLimitBytes = if (ko.isNull("dataLimitBytes")) null else ko.optLong("dataLimitBytes"),
                        expiresAtEpochMs = if (ko.isNull("expiresAtEpochMs")) null else ko.optLong("expiresAtEpochMs"),
                        isCredit = ko.optBoolean("isCredit", false),
                        priceKs = if (ko.isNull("priceKs")) null else ko.optLong("priceKs"),
                        paidAtEpochMs = if (ko.isNull("paidAtEpochMs")) null else ko.optLong("paidAtEpochMs"),
                        // v1.0.8: absent in older files -> null (never moved).
                        movedFromServer = ko.optString("movedFromServer", "").ifEmpty { null },
                    )
                }
                servers += FullBackupServer(
                    name = o.getString("name"),
                    apiUrl = o.getString("apiUrl"),
                    trustSelfSigned = o.getBoolean("trustSelfSigned"),
                    certSha256 = if (o.has("certSha256")) o.optString("certSha256", null) else null,
                    shareDomain = if (o.has("shareDomain")) o.optString("shareDomain", null) else null,
                    keys = keys,
                )
            }
            BackupFile.V2(servers)
        } catch (e: Exception) {
            null
        }
    }
}
