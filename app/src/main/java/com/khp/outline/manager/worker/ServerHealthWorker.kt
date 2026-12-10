package com.khp.outline.manager.worker

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.khp.outline.manager.App
import com.khp.outline.manager.data.SharedPrefsAlertLastSentStore
import com.khp.outline.manager.data.canPostNotifications
import com.khp.outline.manager.data.postKeyAlertNotification
import com.khp.outline.manager.data.postServerHealthNotification
import com.khp.outline.manager.domain.ExpiringKey
import com.khp.outline.manager.domain.ServerHealthDecision
import com.khp.outline.manager.domain.ServerHealthState
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.domain.expiringAlerts
import com.khp.outline.manager.domain.filterAlertsDue
import com.khp.outline.manager.domain.nextServerHealth
import com.khp.outline.manager.widget.PREFS_WIDGET_REACHABILITY
import com.khp.outline.manager.widget.decodeReachability
import com.khp.outline.manager.widget.encodeReachability
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay

/**
 * v1.0.16 (Phase 3, item 3): periodic server-down watch.
 *
 * - Unique work name: [SERVER_HEALTH_UNIQUE_WORK_NAME]
 * - Schedule: periodic, 30 min interval, [ExistingPeriodicWorkPolicy.KEEP].
 * - Constraints: network connected.
 * - Light: ONE cheap GET /server per server per run ([probeServer]).
 *   A failure is re-checked once inside the same run after a short
 *   delay — one run counts as ONE failure only when BOTH probes fail.
 *   The down alert fires only at 3 CONSECUTIVE failed runs (see
 *   [nextServerHealth]) — NEVER on a single failed probe (the false
 *   TH-XI alarm lesson). A success after an alert sends "back online"
 *   and resets the counter.
 * - Silent when disabled or when the notification permission is not
 *   granted: the worker simply does nothing (never crash, never spam).
 * - doWork never throws: a per-server try/catch keeps one bad server
 *   from aborting the rest; the result is always success (the next
 *   periodic run retries naturally — no WorkManager retry storm).
 * - The worker also refreshes the widget's last-known reachability
 *   (cached data only — the widget itself never does network).
 */
class ServerHealthWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as? App ?: return Result.success()
        val repo = app.repository
        // v1.0.17 (item 3): expiring-soon alerts — the refresh path
        // only fires while the app is open, so the 30-minute watch
        // carries them too. Cached keys only (expiry is app-side), no
        // network, and NOT gated on the server-down toggle: the
        // notification permission is the only gate. The shared
        // last-sent store dedups against the refresh path, so a key
        // never notifies twice for the same event in one day.
        if (canPostNotifications(applicationContext)) {
            try {
                val now = System.currentTimeMillis()
                val keys = repo.getAllKeys().map {
                    ExpiringKey(it.serverId, it.keyId, it.name, it.expiresAtEpochMs)
                }
                val alerts = expiringAlerts(keys, now)
                if (alerts.isNotEmpty()) {
                    val store = SharedPrefsAlertLastSentStore(applicationContext)
                    val todayStart = dayStartMs(now)
                    val due = filterAlertsDue(alerts, store.getAll(), todayStart)
                    for (alert in due) postKeyAlertNotification(applicationContext, alert)
                    if (due.isNotEmpty()) store.recordAlerted(due, todayStart)
                }
            } catch (e: Exception) {
                Log.w(TAG, "server-health: expiring check failed", e)
            }
        }
        if (!App.isServerDownAlertsEnabled(app)) return Result.success()
        if (!canPostNotifications(applicationContext)) return Result.success()
        val store = ServerHealthStore(applicationContext)
        val servers = try {
            repo.getAllServers()
        } catch (e: Exception) {
            Log.w(TAG, "server-health: cannot list servers", e)
            return Result.success()
        }
        for (server in servers) {
            try {
                var ok = repo.probeServer(server.id)
                if (!ok) {
                    // Re-check inside the same run: a single transient
                    // failure must not arm the counter on its own.
                    delay(SERVER_HEALTH_RECHECK_DELAY_MS)
                    ok = repo.probeServer(server.id)
                }
                val displayName = server.displayName.ifBlank { server.serverName }
                val (next, decision) = nextServerHealth(store.get(server.id), ok)
                store.put(server.id, next)
                // Widget dots: the post-recheck result is the
                // last-known reachability (a grey dot is display-only,
                // never an alarm).
                updateWidgetReachability(applicationContext, server.id, ok)
                when (decision) {
                    ServerHealthDecision.AlertDown ->
                        postServerHealthNotification(applicationContext, server.id, displayName, down = true)
                    ServerHealthDecision.AlertRecovered ->
                        postServerHealthNotification(applicationContext, server.id, displayName, down = false)
                    ServerHealthDecision.NoAction -> Unit
                }
            } catch (e: Exception) {
                Log.w(TAG, "server-health: probe failed for ${server.id}", e)
            }
        }
        return Result.success()
    }

    companion object {
        const val TAG = "KHP-ServerHealth"
    }
}

/** Unique periodic-work name (stable — the UI uses it to cancel). */
const val SERVER_HEALTH_UNIQUE_WORK_NAME = "khp_server_health"

/**
 * Delay between the first failed probe and the in-run re-check.
 * Short enough to stay cheap, long enough for a transient blip to
 * clear (10 seconds).
 */
const val SERVER_HEALTH_RECHECK_DELAY_MS = 10_000L

/** Enqueue the 30-minute server-health watch (KEEP: never duplicates). */
fun scheduleServerHealth(context: Context) {
    val request = PeriodicWorkRequestBuilder<ServerHealthWorker>(30, TimeUnit.MINUTES)
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build(),
        )
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        SERVER_HEALTH_UNIQUE_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
    )
}

/** Cancel the server-health watch. */
fun cancelServerHealth(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(SERVER_HEALTH_UNIQUE_WORK_NAME)
}

/**
 * Per-server failure counters, in SharedPreferences
 * "khp_server_health" (survives app restarts): `<id>|failures` (int)
 * + `<id>|alert` (boolean). The pure decision lives in
 * [nextServerHealth]; this is only the persistence.
 */
class ServerHealthStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun get(serverId: String): ServerHealthState = ServerHealthState(
        consecutiveFailures = prefs.getInt("$serverId|failures", 0),
        downAlertSent = prefs.getBoolean("$serverId|alert", false),
    )

    fun put(serverId: String, state: ServerHealthState) {
        prefs.edit()
            .putInt("$serverId|failures", state.consecutiveFailures)
            .putBoolean("$serverId|alert", state.downAlertSent)
            .apply()
    }

    companion object {
        const val PREFS_NAME = "khp_server_health"
    }
}

/**
 * Merge one server's reachability into the widget's cached map
 * (SharedPreferences "khp_prefs", [PREFS_WIDGET_REACHABILITY]).
 * Shared by the worker and the ViewModel so both write the same
 * single string the widget reads.
 */
fun updateWidgetReachability(context: Context, serverId: String, online: Boolean) {
    val prefs = context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
    val current = decodeReachability(prefs.getString(PREFS_WIDGET_REACHABILITY, null)).toMutableMap()
    current[serverId] = online
    prefs.edit().putString(PREFS_WIDGET_REACHABILITY, encodeReachability(current)).apply()
}
