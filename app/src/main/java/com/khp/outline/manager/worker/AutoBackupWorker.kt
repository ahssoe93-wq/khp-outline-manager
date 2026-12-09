package com.khp.outline.manager.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.khp.outline.manager.App
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.TelegramSender
import com.khp.outline.manager.data.loadAutoBackupSettings
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * v1.0.7: daily auto-backup to Telegram.
 *
 * One v2 backup file PER SERVER, plus (v1.0.12) ONE combined file with
 * ALL servers sent last, each sent once per configured bot entry
 * (v1.0.11: that bot -> its paired chat ID). The app's own full backup
 * is sent — expiry, credit and price included — so a dead server OR a
 * lost phone restores everything with nothing to re-enter by hand.
 *
 * - Unique work name: [AUTO_BACKUP_UNIQUE_WORK_NAME]
 * - Schedule: periodic, 24h interval, [ExistingPeriodicWorkPolicy.KEEP]
 *   (re-enqueueing never duplicates or resets the timer).
 * - Constraints: network connected.
 * - Resilient: each file is exported + sent inside its own try/catch,
 *   so one file's failure never aborts the others (a failed combined
 *   send never blocks the per-server files); failures are picked up
 *   again on the next run. doWork never throws: only a total failure
 *   caused by a transient network error returns [androidx.work.ListenableWorker.Result.retry];
 *   everything else returns success/failure.
 * - Runs in the background only; it never blocks key creation.
 *
 * The UI wave wires the Settings toggle + Backup-now button to
 * [scheduleAutoBackup] / [cancelAutoBackup] and to [loadAutoBackupSettings] /
 * [com.khp.outline.manager.data.saveAutoBackupSettings].
 */
class AutoBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = try {
            loadAutoBackupSettings(applicationContext)
        } catch (e: Exception) {
            Log.w(TAG, "auto-backup: cannot load settings", e)
            return Result.failure()
        }
        if (!settings.enabled) return Result.success()
        val targets = settings.sendTargets()
        if (targets.isEmpty()) {
            Log.w(TAG, "auto-backup: enabled but no bot entry configured")
            return Result.success()
        }
        val app = applicationContext as? App ?: return Result.failure()
        val repo = app.repository
        // v1.0.12: one build for the whole run — the per-server files and
        // the combined all-servers file come from the same payload, so a
        // server is refreshed once and both files agree with each other.
        val fullServers = try {
            repo.buildFullBackup().first
        } catch (e: IOException) {
            return Result.retry()
        } catch (e: Exception) {
            Log.w(TAG, "auto-backup: cannot build backup", e)
            return Result.failure()
        }
        val runTimestamp = System.currentTimeMillis()
        val outcomes = sendAllServerBackups(fullServers, settings, runTimestamp)
        return decideWorkResult(outcomes)
    }

    companion object {
        const val TAG = "KHP-AutoBackup"
    }
}

/** Unique periodic-work name (stable — the UI wave uses it to cancel). */
const val AUTO_BACKUP_UNIQUE_WORK_NAME = "khp-auto-backup"

/**
 * v1.0.16 (Phase 2, item 2): the default daily backup hour, local
 * time — 09:00. Before this the schedule had no fixed hour (the first
 * run landed ~24h after the toggle); 09:00 is the new default for a
 * fresh enable, and an already-running schedule is untouched until
 * the toggle or the hour changes.
 */
const val DEFAULT_BACKUP_HOUR = 9

/**
 * v1.0.16 (Phase 2, item 2): millis from [nowMs] until the next
 * occurrence of [hour]:00 local time. The next occurrence is strictly
 * in the future — when now is exactly on the hour (or past it), the
 * answer is tomorrow at that hour. Out-of-range hours are clamped to
 * 0-23. Pure / unit-testable.
 */
fun millisUntilNextBackupHour(hour: Int, nowMs: Long): Long {
    val h = hour.coerceIn(0, 23)
    val target = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(java.util.Calendar.HOUR_OF_DAY, h)
        set(java.util.Calendar.MINUTE, 0)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val next = if (target <= nowMs) target + 24L * 60 * 60 * 1000 else target
    return next - nowMs
}

/**
 * Enqueue the daily auto-backup (KEEP: never duplicates the schedule).
 * The first run lands on the next [hour]:00 local time, then every
 * 24h after that. No-arg callers get the default hour.
 */
@Suppress("DEPRECATION") // (long, TimeUnit) ctor avoids java.time on minSdk 24
fun scheduleAutoBackup(context: Context, hour: Int = DEFAULT_BACKUP_HOUR) {
    val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(
            millisUntilNextBackupHour(hour, System.currentTimeMillis()),
            TimeUnit.MILLISECONDS,
        )
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build(),
        )
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        AUTO_BACKUP_UNIQUE_WORK_NAME,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
    )
}

/**
 * v1.0.16 (Phase 2, item 2): move the daily backup to a new hour.
 * KEEP alone would ignore the new request while the old work still
 * exists, so the old work is cancelled first and the new request is
 * then enqueued with KEEP (still a single unique work, never a
 * duplicate). The next run lands on the next [hour]:00.
 */
fun rescheduleAutoBackup(context: Context, hour: Int) {
    cancelAutoBackup(context)
    scheduleAutoBackup(context, hour)
}

/** Cancel the daily auto-backup. */
fun cancelAutoBackup(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(AUTO_BACKUP_UNIQUE_WORK_NAME)
}

/** Caption for a server's backup file: `🤎<ServerName>_<YYYY-MM-DD_HH-MM>`. */
fun autoBackupCaption(serverName: String, timestampMs: Long): String =
    "🤎${serverName}_${BackupCodec.backupTimestamp(timestampMs)}"

/** Outcome of backing up one server. */
data class ServerBackupOutcome(
    val serverName: String,
    val sentToChats: Int,
    val networkError: Boolean,
)

/**
 * Export + send ONE server's backup to every configured bot entry (that
 * bot -> its paired chat ID; blank/incomplete entries are skipped).
 * Returns how many entries received it and whether a transient network
 * error was seen. Pure / testable: [send] defaults to null, meaning the
 * real Telegram sender with each entry's own token; tests pass a fake
 * that records the chat IDs it was asked to send to.
 */
suspend fun sendServerBackup(
    serverName: String,
    json: String,
    settings: AutoBackupSettings,
    timestampMs: Long = System.currentTimeMillis(),
    send: ((chatId: String, bytes: ByteArray, fileName: String, caption: String) -> TelegramSender.TelegramSendResult)? = null,
): ServerBackupOutcome {
    val bytes = json.toByteArray(Charsets.UTF_8)
    val fileName = BackupCodec.backupFileName(serverName, timestampMs)
    val caption = autoBackupCaption(serverName, timestampMs)
    var sent = 0
    var networkError = false
    for (target in settings.sendTargets()) {
        val result = if (send != null) {
            send(target.chatId, bytes, fileName, caption)
        } else {
            TelegramSender.sendDocumentDetailed(
                target.botToken,
                target.chatId,
                bytes,
                fileName,
                caption,
            )
        }
        when (result) {
            TelegramSender.TelegramSendResult.Success -> sent++
            TelegramSender.TelegramSendResult.NetworkError -> networkError = true
            else -> Unit // HttpError / InvalidInput: config problem, retry won't help
        }
    }
    return ServerBackupOutcome(serverName, sent, networkError)
}

/** v1.0.12: the combined backup's pseudo-server name — one file for ALL servers. */
const val COMBINED_BACKUP_SERVER_NAME = "ALL_SERVERS"

/** v1.0.12: filename for the combined all-servers backup file. */
fun combinedBackupFileName(timestampMs: Long): String =
    BackupCodec.backupFileName(COMBINED_BACKUP_SERVER_NAME, timestampMs)

/** v1.0.12: caption for the combined all-servers backup file. */
fun combinedBackupCaption(timestampMs: Long): String =
    autoBackupCaption(COMBINED_BACKUP_SERVER_NAME, timestampMs)

/**
 * v1.0.12: send the combined all-servers backup — the existing full-backup
 * v2 JSON ([BackupCodec.exportFull]) with every server in it. Same
 * filename/caption shape as a per-server file, with ALL_SERVERS as the
 * name. Thin wrapper over [sendServerBackup]; the send loop (every
 * configured bot entry, that bot -> its paired chat ID) is shared.
 */
suspend fun sendCombinedBackup(
    json: String,
    settings: AutoBackupSettings,
    timestampMs: Long = System.currentTimeMillis(),
    send: ((chatId: String, bytes: ByteArray, fileName: String, caption: String) -> TelegramSender.TelegramSendResult)? = null,
): ServerBackupOutcome =
    sendServerBackup(COMBINED_BACKUP_SERVER_NAME, json, settings, timestampMs, send)

/**
 * v1.0.12: send a whole run's backups — one file per server FIRST, then
 * ONE combined all-servers file LAST, all sharing [timestampMs] (one run
 * timestamp, so the per-server files and the combined file match). The
 * combined file is skipped when there are no servers. Pure / testable:
 * [send] defaults to null (the real Telegram sender); tests pass a fake.
 *
 * Resilient like the old per-server loop: each file is exported + sent
 * inside its own try/catch, so one file's failure never aborts the
 * others — a failed combined send still leaves the per-server files
 * sent (and vice versa). An [IOException] marks the outcome as a
 * transient network error (retry-eligible); anything else is recorded
 * as a plain failure (no logging here — this function is unit-tested
 * under plain JVM, where android.util.Log is a stub).
 */
suspend fun sendAllServerBackups(
    fullServers: List<BackupCodec.FullBackupServer>,
    settings: AutoBackupSettings,
    timestampMs: Long = System.currentTimeMillis(),
    send: ((chatId: String, bytes: ByteArray, fileName: String, caption: String) -> TelegramSender.TelegramSendResult)? = null,
): List<ServerBackupOutcome> {
    val outcomes = mutableListOf<ServerBackupOutcome>()
    for (server in fullServers) {
        val outcome = try {
            val json = BackupCodec.exportSingleServer(server)
            sendServerBackup(server.name, json, settings, timestampMs, send)
        } catch (e: IOException) {
            ServerBackupOutcome(server.name, sentToChats = 0, networkError = true)
        } catch (e: Exception) {
            // No Log here: this is a pure / unit-testable function and
            // android.util.Log is a stub under JVM unit tests.
            ServerBackupOutcome(server.name, sentToChats = 0, networkError = false)
        }
        outcomes += outcome
    }
    if (fullServers.isNotEmpty()) {
        val combined = try {
            val json = BackupCodec.exportFull(fullServers)
            sendCombinedBackup(json, settings, timestampMs, send)
        } catch (e: IOException) {
            ServerBackupOutcome(COMBINED_BACKUP_SERVER_NAME, sentToChats = 0, networkError = true)
        } catch (e: Exception) {
            // No Log here, same as above.
            ServerBackupOutcome(COMBINED_BACKUP_SERVER_NAME, sentToChats = 0, networkError = false)
        }
        outcomes += combined
    }
    return outcomes
}

/**
 * doWork's result from the run's outcomes (per-server files + the
 * combined file). Retry ONLY when nothing
 * was sent anywhere and at least one file hit a transient network error;
 * a partial success (or a pure config failure) returns success — the
 * failed servers are picked up again on the next daily run, and resending
 * the ones that already went out would spam the chats.
 */
fun decideWorkResult(outcomes: List<ServerBackupOutcome>): androidx.work.ListenableWorker.Result {
    if (outcomes.isEmpty()) return androidx.work.ListenableWorker.Result.success()
    val anySent = outcomes.any { it.sentToChats > 0 }
    val anyNetworkError = outcomes.any { it.networkError }
    return if (!anySent && anyNetworkError) androidx.work.ListenableWorker.Result.retry()
    else androidx.work.ListenableWorker.Result.success()
}
