package com.khp.outline.manager.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.widget.RemoteViews
import com.khp.outline.manager.App
import com.khp.outline.manager.MainActivity
import com.khp.outline.manager.R
import com.khp.outline.manager.domain.UsageFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * v1.0.16 (Phase 3, item 4): home-screen widget — CLASSIC
 * AppWidgetProvider + RemoteViews (no Glance, no new dependency).
 *
 * Content: today's sales (keys + total Ks, from the Room sales
 * ledger) and one row per server with its name + online dot (green =
 * reachable, grey = unknown / offline — from the LAST-KNOWN
 * reachability, never a live probe).
 *
 * The widget NEVER does network: [onUpdate] reads the cached Room
 * ledger + the cached reachability string only, on Dispatchers.IO
 * via [goAsync] (onUpdate itself runs on the main thread). Updates
 * happen on the 30-minute schedule ([updatePeriodMillis] in
 * khp_widget_info.xml) and whenever the app refreshes or records a
 * sale ([refreshKhpWidget], called from MainViewModel). Tapping the
 * widget opens the app.
 */
class KhpWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } catch (e: Exception) {
                // A widget update must never crash the app — the next
                // scheduled update retries.
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val ONLINE_GREEN = Color.parseColor("#39FF14")
        private val OFFLINE_GREY = Color.parseColor("#8A8A8A")

        /** Load the cached snapshot and push it into every widget id. */
        suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val app = context.applicationContext as? App ?: return
            val sales = app.db.saleDao().getAll()
            val servers = app.db.serverDao().getAll()
            val prefs = context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
            val reachability = decodeReachability(prefs.getString(PREFS_WIDGET_REACHABILITY, null))
            val snapshot = buildWidgetSnapshot(sales, servers, reachability)
            for (widgetId in appWidgetIds) {
                appWidgetManager.updateAppWidget(widgetId, buildViews(context, snapshot))
            }
        }

        /** RemoteViews for one snapshot (dark, neon-green accents). */
        fun buildViews(context: Context, snapshot: WidgetSnapshot): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_khp)
            views.setTextViewText(R.id.widget_title, context.getString(R.string.widget_today_sales))
            val salesText = if (snapshot.salesKeys > 0) {
                context.getString(
                    R.string.widget_sales_summary,
                    snapshot.salesKeys,
                    UsageFormat.formatKs(snapshot.salesTotalKs),
                )
            } else {
                context.getString(R.string.widget_no_sales)
            }
            views.setTextViewText(R.id.widget_sales, salesText)
            views.removeAllViews(R.id.widget_servers)
            for (server in snapshot.servers) {
                val row = RemoteViews(context.packageName, R.layout.widget_server_row)
                row.setTextViewText(R.id.widget_server_dot, "●")
                row.setTextColor(
                    R.id.widget_server_dot,
                    if (server.online == true) ONLINE_GREEN else OFFLINE_GREY,
                )
                row.setTextViewText(R.id.widget_server_name, server.displayName)
                views.addView(R.id.widget_servers, row)
            }
            val openApp = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            views.setOnClickPendingIntent(R.id.widget_root, openApp)
            return views
        }
    }
}

/**
 * Ask the widget to refresh now (called from MainViewModel after a
 * refresh or a sale). No-op when no widget is placed — the provider
 * then never runs. The broadcast triggers [AppWidgetProvider.onUpdate]
 * for every placed instance.
 */
fun refreshKhpWidget(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, KhpWidgetProvider::class.java))
    if (ids.isEmpty()) return
    val intent = Intent(context, KhpWidgetProvider::class.java).apply {
        action = AppWidgetManager.ACTION_APPWIDGET_UPDATE
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids)
    }
    context.sendBroadcast(intent)
}
