package com.khp.outline.manager.domain

/**
 * Create one key on SG+JP+TH at once (v1.0.8, user 2026-12-09 ~03:06–03:08).
 *
 * One form, tick the servers, one base name (e.g. KHP-VPN2) — the app
 * auto-adds -SG / -JP / -TH per server, same GB + expiry on all three.
 * One Create & Copy produces three keys and three links.
 *
 * Pure functions only, so the rules are unit-testable without a server.
 */
object MultiCreate {

    /**
     * The key name on one server: base name + '-' + that server's short
     * code (reuses [MoveKey.shortServerCode]). "KHP-VPN2" on "SG-FREE"
     * -> "KHP-VPN2-SG"; on "Test" (no '-') -> "KHP-VPN2-TEST". A server
     * whose display name yields no code keeps the plain base name.
     * The base name is trimmed, never otherwise changed.
     */
    fun suffixedKeyName(baseName: String, serverDisplayName: String): String {
        val base = baseName.trim()
        val code = MoveKey.shortServerCode(serverDisplayName)
        return if (code.isEmpty()) base else "$base-$code"
    }

    /**
     * One preview line, the sample's format:
     * "KHP-VPN2-SG • 400 GB • Exp 9/1/2027". GB and expiry are omitted
     * when not chosen (a plain custom create). Expiry shows the last
     * valid day, same as the key list ([MoveKey.formatExpiryDMY]).
     */
    fun formatPreviewLine(keyName: String, gb: Long?, expiresAtEpochMs: Long?): String {
        val parts = mutableListOf(keyName)
        if (gb != null) parts += "$gb GB"
        if (expiresAtEpochMs != null) parts += "Exp ${MoveKey.formatExpiryDMY(expiresAtEpochMs)}"
        return parts.joinToString(" • ")
    }
}

/**
 * Per-server outcome of a multi-server create. [Created] and
 * [AlreadyCreated] both carry a usable key id (the link can be copied);
 * [Failed] means that server got nothing and can be retried.
 */
sealed class ServerCreateResult {
    abstract val serverId: String

    /** A fresh key was created on this server. */
    data class Created(override val serverId: String, val keyId: String) : ServerCreateResult()

    /** A key with the suffixed name already exists there — skipped, never duplicated. */
    data class AlreadyCreated(override val serverId: String, val keyId: String) : ServerCreateResult()

    /** Nothing was created on this server (unreachable / create error). */
    data class Failed(override val serverId: String) : ServerCreateResult()
}

/** The aggregate of one multi-server create attempt. */
data class MultiCreateSummary(
    val created: List<ServerCreateResult.Created>,
    val alreadyCreated: List<ServerCreateResult.AlreadyCreated>,
    val failed: List<ServerCreateResult.Failed>,
) {
    /** No server failed and at least one server has the key. */
    val allSucceeded: Boolean get() = failed.isEmpty() && (created.isNotEmpty() || alreadyCreated.isNotEmpty())
    val hasFailure: Boolean get() = failed.isNotEmpty()
    /** Server ids a retry must re-run — servers that already have the key are never re-created. */
    val failedServerIds: List<String> get() = failed.map { it.serverId }
}

/** Split one attempt's results into created / already-created / failed. */
fun summarizeMultiCreate(results: List<ServerCreateResult>): MultiCreateSummary = MultiCreateSummary(
    created = results.filterIsInstance<ServerCreateResult.Created>(),
    alreadyCreated = results.filterIsInstance<ServerCreateResult.AlreadyCreated>(),
    failed = results.filterIsInstance<ServerCreateResult.Failed>(),
)
