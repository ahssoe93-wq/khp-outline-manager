package com.khp.outline.manager.widget

import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.salesToday
import com.khp.outline.manager.domain.summarizeSales

/**
 * v1.0.16 (Phase 3, item 4): home-screen widget data — pure snapshot
 * building from CACHED data only. The widget NEVER triggers a network
 * refresh: today's sales come from the Room sales ledger and the
 * server dots come from the last-known reachability the ViewModel
 * persists on every refresh.
 */

/** One server row on the widget: name + last-known dot state. */
data class WidgetServerRow(
    val serverId: String,
    val displayName: String,
    /** True = reachable, false = unreachable, null = never checked. */
    val online: Boolean?,
)

/** Everything the widget shows, built from cached data. */
data class WidgetSnapshot(
    val salesKeys: Int,
    val salesTotalKs: Long,
    val servers: List<WidgetServerRow>,
)

/**
 * Pure snapshot: today's sales (same-day filter + totals as the
 * in-app today summary — dontCount sales never count, via
 * [summarizeSales]) and one row per server, in display-name order,
 * with the cached reachability (null when never checked = grey dot).
 */
fun buildWidgetSnapshot(
    sales: List<SaleRecord>,
    servers: List<ServerEntity>,
    reachability: Map<String, Boolean>,
    nowMs: Long = System.currentTimeMillis(),
): WidgetSnapshot {
    val totals = summarizeSales(salesToday(sales, nowMs))
    val rows = servers
        .sortedWith(compareBy({ it.displayName.lowercase() }, { it.id }))
        .map { server ->
            WidgetServerRow(
                serverId = server.id,
                displayName = server.displayName.ifBlank { server.serverName },
                online = reachability[server.id],
            )
        }
    return WidgetSnapshot(totals.keys, totals.totalKs, rows)
}

// ------------------------------------------- reachability persistence ---

/**
 * The reachability map the ViewModel persists on every refresh and
 * the widget reads without any network call. One string in
 * SharedPreferences "khp_prefs" under [PREFS_WIDGET_REACHABILITY]:
 * entries `serverId=1` / `serverId=0` joined by `;`. Server ids are
 * UUIDs (no `=` or `;` inside), so the format is unambiguous.
 */
const val PREFS_WIDGET_REACHABILITY = "widget_server_reachability"

/** Pure encode: `id=1;id=0` (empty map = empty string). */
fun encodeReachability(reachability: Map<String, Boolean>): String =
    reachability.entries.joinToString(";") { (id, online) -> "$id=${if (online) 1 else 0}" }

/** Pure decode: malformed entries are skipped, never crash. */
fun decodeReachability(raw: String?): Map<String, Boolean> {
    if (raw.isNullOrBlank()) return emptyMap()
    val out = mutableMapOf<String, Boolean>()
    for (entry in raw.split(";")) {
        val parts = entry.split("=")
        if (parts.size != 2) continue
        val online = when (parts[1]) {
            "1" -> true
            "0" -> false
            else -> continue
        }
        out[parts[0]] = online
    }
    return out
}
