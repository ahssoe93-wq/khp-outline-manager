package com.khp.outline.manager.data

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.khp.outline.manager.MainActivity
import com.khp.outline.manager.R
import com.khp.outline.manager.domain.AlertKind
import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.PendingAlert
import com.khp.outline.manager.domain.alertDedupKey
import com.khp.outline.manager.domain.lastValidDayMs
import com.khp.outline.manager.worker.RenewKeyReceiver

/**
 * v1.0.16 (Phase 3): system notifications for key + server alerts
 * (leak detective, near-limit / fast-use, GB-out prediction,
 * server-down / back-online). The in-app warning row keeps showing
 * while a condition holds; the notification fires at most once per
 * key per day per condition (see [AlertLastSentStore]).
 *
 * Never crashes, never spams: posting without POST_NOTIFICATIONS
 * (Android 13+) is a no-op — [canPostNotifications] guards every
 * post, and the server-health worker checks it before doing any
 * work at all.
 */

/** Single channel for every key + server alert. */
const val ALERT_CHANNEL_ID = "khp_alerts"

/** Create the alert channel (called from App.onCreate). */
fun createAlertNotificationChannel(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        ?: return
    val channel = NotificationChannel(
        ALERT_CHANNEL_ID,
        context.getString(R.string.notif_channel_alerts),
        NotificationManager.IMPORTANCE_DEFAULT,
    )
    manager.createNotificationChannel(channel)
}

/**
 * True when a notification would actually show. Below Android 13
 * the permission is install-time (always true here); on 13+ it
 * needs the runtime grant.
 */
fun canPostNotifications(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
}

/**
 * v1.0.18 (item 5): TRUE when an alert notification would actually
 * reach the user — the runtime permission (Android 13+) AND the
 * system notifications toggle must both be on. The Settings one-time
 * reminder reads this.
 */
fun areAlertNotificationsEnabled(context: Context): Boolean =
    canPostNotifications(context) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()

/** v1.0.18 (item 5): "khp_prefs" flag — the notifications-off reminder has been shown once. */
const val PREFS_NOTIF_OFF_REMINDER_SHOWN = "notif_off_reminder_shown"

/** Stable notification id per key + condition, so re-posts replace. */
fun alertNotificationId(alert: PendingAlert): Int =
    alertDedupKey(alert.serverId, alert.keyId, alert.kind).hashCode()

/** Stable notification id per server + down/recovered. */
fun serverHealthNotificationId(serverId: String, down: Boolean): Int =
    "khp_server_health/$serverId/${if (down) "down" else "back"}".hashCode()

private fun postNotification(context: Context, id: Int, title: String, body: String) {
    if (!canPostNotifications(context)) return
    val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .build()
    try {
        NotificationManagerCompat.from(context).notify(id, notification)
    } catch (e: SecurityException) {
        // Permission revoked between the check and the post — the
        // alert simply does not show; never crash on it.
    }
}

/**
 * v1.0.18 (item 10): the "Open app" tap target for a key alert —
 * tapping the notification body (or the Open app button) opens the
 * app. The request code is per key so two keys never share one
 * PendingIntent.
 */
private fun openAppPendingIntent(context: Context, serverId: String, keyId: String): PendingIntent {
    val intent = Intent(context, MainActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
    }
    return PendingIntent.getActivity(
        context, "open/$serverId/$keyId".hashCode(),
        intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/**
 * v1.0.18 (item 10): the "Renew 1M" action — fires
 * [RenewKeyReceiver], which enqueues the renewal work. The kind
 * travels in the extras so the confirmation can REPLACE this exact
 * notification (same id).
 */
private fun renewPendingIntent(context: Context, alert: PendingAlert): PendingIntent {
    val intent = Intent(context, RenewKeyReceiver::class.java).apply {
        action = RenewKeyReceiver.ACTION_RENEW_KEY
        putExtra(RenewKeyReceiver.EXTRA_SERVER_ID, alert.serverId)
        putExtra(RenewKeyReceiver.EXTRA_KEY_ID, alert.keyId)
        putExtra(RenewKeyReceiver.EXTRA_KIND, alert.kind.name)
    }
    return PendingIntent.getBroadcast(
        context, "renew/${alert.serverId}/${alert.keyId}/${alert.kind.name}".hashCode(),
        intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )
}

/** Post one key alert (title/body per condition, from strings). */
fun postKeyAlertNotification(context: Context, alert: PendingAlert) {
    val (title, body) = when (alert.kind) {
        AlertKind.NearLimit -> context.getString(R.string.notif_near_limit_title) to
            context.getString(R.string.notif_near_limit_body, alert.keyName, alert.arg1 ?: "", alert.arg2 ?: "")
        AlertKind.FastUse -> context.getString(R.string.notif_fast_use_title) to
            context.getString(R.string.notif_fast_use_body, alert.keyName, alert.arg1 ?: "")
        AlertKind.Leak -> context.getString(R.string.notif_leak_title, alert.keyName) to
            context.getString(R.string.notif_leak_body, alert.keyName, alert.arg1 ?: "", alert.arg2 ?: "")
        AlertKind.GbOut -> context.getString(R.string.notif_gb_out_title) to
            context.getString(R.string.notif_gb_out_body, alert.keyName, alert.arg1 ?: "")
        AlertKind.Expiring3Days -> context.getString(R.string.notif_expiring_3days_title) to
            context.getString(R.string.notif_expiring_3days_body, alert.keyName)
        AlertKind.ExpiringToday -> context.getString(R.string.notif_expiring_today_title) to
            context.getString(R.string.notif_expiring_today_body, alert.keyName)
    }
    if (!canPostNotifications(context)) return
    val builder = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .setContentIntent(openAppPendingIntent(context, alert.serverId, alert.keyId))
    // v1.0.18 (item 10): expiring-soon notifications carry "Renew 1M"
    // + "Open app" actions (sample v1019-ideas-6-7-sample.png panel 6).
    // Other alert kinds keep the body tap only.
    if (alert.kind == AlertKind.Expiring3Days || alert.kind == AlertKind.ExpiringToday) {
        builder.addAction(0, context.getString(R.string.notif_renew_action), renewPendingIntent(context, alert))
        builder.addAction(0, context.getString(R.string.notif_open_app), openAppPendingIntent(context, alert.serverId, alert.keyId))
    }
    try {
        NotificationManagerCompat.from(context).notify(alertNotificationId(alert), builder.build())
    } catch (e: SecurityException) {
        // Permission revoked between the check and the post — the
        // alert simply does not show; never crash on it.
    }
}

/**
 * v1.0.18 (item 10): the renewal confirmation, posted by
 * [com.khp.outline.manager.worker.RenewKeyWorker]. It REPLACES the
 * expiring alert it came from (same notification id), so no stale
 * "expiring" notice is left behind. [newExpiryMs] is the renewed
 * expiry (null = the renewal failed — the confirmation says so and
 * nothing was recorded).
 */
fun postRenewalConfirmation(context: Context, alert: PendingAlert, newExpiryMs: Long?, success: Boolean) {
    val (title, body) = if (success) {
        context.getString(R.string.notif_renewed_title) to context.getString(
            R.string.notif_renewed_body,
            alert.keyName,
            newExpiryMs?.let { ExpiryInput.formatDateDdMmYyyy(lastValidDayMs(it)) } ?: "",
        )
    } else {
        context.getString(R.string.notif_renew_failed_title) to
            context.getString(R.string.notif_renew_failed_body, alert.keyName)
    }
    if (!canPostNotifications(context)) return
    val notification = NotificationCompat.Builder(context, ALERT_CHANNEL_ID)
        .setSmallIcon(R.mipmap.ic_launcher)
        .setContentTitle(title)
        .setContentText(body)
        .setAutoCancel(true)
        .setContentIntent(openAppPendingIntent(context, alert.serverId, alert.keyId))
        .build()
    try {
        NotificationManagerCompat.from(context).notify(alertNotificationId(alert), notification)
    } catch (e: SecurityException) {
        // Permission revoked between the check and the post — never crash.
    }
}

/** Post a server-down or back-online notice. */
fun postServerHealthNotification(context: Context, serverId: String, serverName: String, down: Boolean) {
    val title = if (down) {
        context.getString(R.string.notif_server_down_title, serverName)
    } else {
        context.getString(R.string.notif_server_back_title, serverName)
    }
    val body = if (down) {
        context.getString(R.string.notif_server_down_body, serverName)
    } else {
        context.getString(R.string.notif_server_back_body, serverName)
    }
    postNotification(context, serverHealthNotificationId(serverId, down), title, body)
}

/**
 * Last-notified day per key + condition, in SharedPreferences
 * "khp_alert_last_sent": dedup key -> device-local day start (ms).
 * The ViewModel reads the map, filters with [filterAlertsDue], posts,
 * then records today for the posted alerts.
 */
class SharedPrefsAlertLastSentStore(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    /** dayStartMs of the last notification for this dedup key, or null. */
    fun getLastAlertDayStart(dedupKey: String): Long? {
        val stored = prefs.getLong(dedupKey, -1L)
        return if (stored < 0) null else stored
    }

    /** All stored entries (for one filter pass over many alerts). */
    fun getAll(): Map<String, Long> =
        prefs.all.mapNotNull { (key, value) ->
            (value as? Long)?.takeIf { it >= 0 }?.let { key to it }
        }.toMap()

    /** Record that these alerts were notified today. */
    fun recordAlerted(alerts: List<PendingAlert>, todayStartMs: Long) {
        val editor = prefs.edit()
        for (alert in alerts) {
            editor.putLong(alertDedupKey(alert.serverId, alert.keyId, alert.kind), todayStartMs)
        }
        editor.apply()
    }

    companion object {
        const val PREFS_NAME = "khp_alert_last_sent"
    }
}
