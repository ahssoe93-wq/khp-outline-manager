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
 * v1.0.9 (still version 2, all new fields optional): each key also carries
 * its creation time + dontCount / TG / VIBER flags, and each server carries
 * a "sales" array with its sales ledger. Old v2 files without them import
 * exactly as before (null / false / empty).
 *
 * v1.0.13 (still version 2, all new fields optional): each key also
 * carries "isDisabled" + "previousLimitBytes" — a disabled key restores
 * with server limit 0 and keeps its remembered limit for enable. Old v2
 * files without them import exactly as before (enabled).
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
        /**
         * v1.0.9: creation time (null = unknown / key made before v1.0.7).
         * Absent in older files; restore must not wipe an existing value.
         */
        val createdAtEpochMs: Long? = null,
        /** v1.0.9: "Don't count as a sale" flag (false in older files). */
        val dontCount: Boolean = false,
        /** v1.0.9: TG badge flag (false in older files). */
        val isTelegram: Boolean = false,
        /** v1.0.9: VIBER badge flag (false in older files). */
        val isViber: Boolean = false,
        /**
         * v1.0.13: switched-off state (false in older files — a restore
         * of an old backup enables the key) + the limit to restore on
         * enable (null = the key had no limit). When disabled,
         * [dataLimitBytes] is 0 — the actual server limit — and this
         * field is what remembers the real plan.
         */
        val isDisabled: Boolean = false,
        val previousLimitBytes: Long? = null,
    )

    /**
     * v1.0.9: one recorded sale, nested inside its server's object in the
     * v2 file (keeps per-server auto-backup files self-contained). All
     * fields mirror [SaleRecord]; [createdAtEpochMs] is the SALE time
     * (creation / renewal / payment), not the key's creation time.
     * Nullable fields are omitted from the JSON when null.
     */
    data class FullBackupSale(
        val keyId: String,
        val keyName: String,
        val createdAtEpochMs: Long,
        val termMonths: Int?,
        val termDays: Int?,
        val priceKs: Long?,
        val isCredit: Boolean = false,
        val paidAtEpochMs: Long? = null,
        val dontCount: Boolean = false,
    )

    /** v2: one server with its keys. */
    data class FullBackupServer(
        val name: String,
        val apiUrl: String,
        val trustSelfSigned: Boolean,
        val certSha256: String?,
        val shareDomain: String?,
        val keys: List<FullBackupKey>,
        /** v1.0.9: this server's sales ledger (empty in older files). */
        val sales: List<FullBackupSale> = emptyList(),
    )

    sealed interface BackupFile {
        data class V1(val servers: List<BackupServer>) : BackupFile
        data class V2(
            val servers: List<FullBackupServer>,
            /**
             * v1.0.18 (item 3): the password-locked bot entries, or
             * null when the file carries no secrets (no password was
             * set at export). The password itself is never in the file.
             */
            val backupSecrets: BackupSecrets.Encrypted? = null,
        ) : BackupFile
    }

    // ---------- v2 export ----------

    /**
     * v1.0.7: export exactly ONE server — a v2 file with a one-element
     * server list, same format as [exportFull]. One file per server, so
     * only the dead server is restored and the others stay untouched.
     * Thin wrapper; the restore loop already iterates file.servers, so a
     * one-server file imports cleanly.
     */
    fun exportSingleServer(
        server: FullBackupServer,
        backupSecrets: BackupSecrets.Encrypted? = null,
    ): String = exportFull(listOf(server), backupSecrets)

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
    fun backupFileName(serverName: String, timestampMs: Long): String =
        "outline_${sanitiseServerName(serverName)}_${backupTimestamp(timestampMs)}.json"

    /**
     * v1.0.18 (item 6): the on-key-change backup filename, e.g.
     * `outline_SG-FREE_CHANGE_2026-12-11_01-15.json` — the `_CHANGE`
     * marker keeps these files from ever mixing with the normal daily
     * backups. Same sanitising as [backupFileName].
     */
    fun backupChangeFileName(serverName: String, timestampMs: Long): String =
        "outline_${sanitiseServerName(serverName)}_CHANGE_${backupTimestamp(timestampMs)}.json"

    private fun sanitiseServerName(serverName: String): String =
        serverName.trim().ifEmpty { "server" }
            .replace(Regex("[^A-Za-z0-9._-]+"), "_")
            .trim('_', '.')
            .ifEmpty { "server" }

    fun exportFull(
        servers: List<FullBackupServer>,
        /**
         * v1.0.18 (item 3): the password-locked bot entries, or null
         * for a file without secrets (today's behaviour — nothing in
         * the file changes when this is null).
         */
        backupSecrets: BackupSecrets.Encrypted? = null,
    ): String {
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
                    // v1.0.9: only when present/true, so old readers ignore
                    // them and old files stay byte-compatible in shape.
                    if (k.createdAtEpochMs != null) put("createdAtEpochMs", k.createdAtEpochMs)
                    if (k.dontCount) put("dontCount", true)
                    if (k.isTelegram) put("isTelegram", true)
                    if (k.isViber) put("isViber", true)
                    // v1.0.13: only when disabled / present, so old
                    // readers ignore them and old files stay
                    // byte-compatible in shape.
                    if (k.isDisabled) put("isDisabled", true)
                    if (k.previousLimitBytes != null) put("previousLimitBytes", k.previousLimitBytes)
                })
            }
            // v1.0.9: this server's sales ledger. Omitted when empty, so a
            // server with no sales exports exactly like before.
            val salesArr = JSONArray()
            for (sale in s.sales) {
                salesArr.put(JSONObject().apply {
                    put("keyId", sale.keyId)
                    put("keyName", sale.keyName)
                    put("createdAtEpochMs", sale.createdAtEpochMs)
                    if (sale.termMonths != null) put("termMonths", sale.termMonths)
                    if (sale.termDays != null) put("termDays", sale.termDays)
                    if (sale.priceKs != null) put("priceKs", sale.priceKs)
                    put("isCredit", sale.isCredit)
                    if (sale.paidAtEpochMs != null) put("paidAtEpochMs", sale.paidAtEpochMs)
                    put("dontCount", sale.dontCount)
                })
            }
            arr.put(JSONObject().apply {
                put("name", s.name)
                put("apiUrl", s.apiUrl)
                put("trustSelfSigned", s.trustSelfSigned)
                if (s.certSha256 != null) put("certSha256", s.certSha256)
                if (s.shareDomain != null) put("shareDomain", s.shareDomain)
                put("keys", keysArr)
                if (salesArr.length() > 0) put("sales", salesArr)
            })
        }
        return JSONObject().apply {
            put("version", 2)
            put("servers", arr)
            // v1.0.18 (item 3): only when secrets were locked in —
            // a null here exports exactly like before.
            if (backupSecrets != null) {
                put("backupSecrets", JSONObject(backupSecrets.toJson()))
            }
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
                        // v1.0.9: absent in older files -> null / false.
                        createdAtEpochMs = if (ko.isNull("createdAtEpochMs")) null else ko.optLong("createdAtEpochMs"),
                        dontCount = ko.optBoolean("dontCount", false),
                        isTelegram = ko.optBoolean("isTelegram", false),
                        isViber = ko.optBoolean("isViber", false),
                        // v1.0.13: absent in older files -> enabled, no
                        // remembered limit (old backups restore as enabled).
                        isDisabled = ko.optBoolean("isDisabled", false),
                        previousLimitBytes = if (ko.isNull("previousLimitBytes")) null else ko.optLong("previousLimitBytes"),
                    )
                }
                // v1.0.9: the sales ledger. Absent in older files -> empty.
                // A malformed entry is skipped (sales are secondary data;
                // one bad row must not reject the whole backup).
                val sales = mutableListOf<FullBackupSale>()
                val salesArr = o.optJSONArray("sales")
                if (salesArr != null) {
                    for (j in 0 until salesArr.length()) {
                        val so = salesArr.optJSONObject(j) ?: continue
                        val keyId = so.optString("keyId", "")
                        val keyName = so.optString("keyName", "")
                        if (keyId.isEmpty() || keyName.isEmpty()) continue
                        if (so.isNull("createdAtEpochMs")) continue
                        sales += FullBackupSale(
                            keyId = keyId,
                            keyName = keyName,
                            createdAtEpochMs = so.optLong("createdAtEpochMs"),
                            termMonths = if (so.isNull("termMonths")) null else so.optInt("termMonths"),
                            termDays = if (so.isNull("termDays")) null else so.optInt("termDays"),
                            priceKs = if (so.isNull("priceKs")) null else so.optLong("priceKs"),
                            isCredit = so.optBoolean("isCredit", false),
                            paidAtEpochMs = if (so.isNull("paidAtEpochMs")) null else so.optLong("paidAtEpochMs"),
                            dontCount = so.optBoolean("dontCount", false),
                        )
                    }
                }
                servers += FullBackupServer(
                    name = o.getString("name"),
                    apiUrl = o.getString("apiUrl"),
                    trustSelfSigned = o.getBoolean("trustSelfSigned"),
                    certSha256 = if (o.has("certSha256")) o.optString("certSha256", null) else null,
                    shareDomain = if (o.has("shareDomain")) o.optString("shareDomain", null) else null,
                    keys = keys,
                    sales = sales,
                )
            }
            // v1.0.18 (item 3): the password-locked bot entries,
            // on the ROOT object (not per server). Absent / malformed
            // in older files -> null (no secrets).
            val backupSecrets = root.optJSONObject("backupSecrets")?.let {
                BackupSecrets.Encrypted.fromJson(it.toString())
            }
            BackupFile.V2(servers, backupSecrets)
        } catch (e: Exception) {
            null
        }
    }
}
