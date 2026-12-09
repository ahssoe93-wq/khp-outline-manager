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
 * One v2 backup file PER SERVER (never one combined file), sent once
 * per configured bot entry (v1.0.11: that bot -> its paired chat ID). The app's own full backup is sent — expiry, credit
 * and price included — so a dead server OR a lost phone restores
 * everything with nothing to re-enter by hand.
 *
 * - Unique work name: [AUTO_BACKUP_UNIQUE_WORK_NAME]
 * - Schedule: periodic, 24h interval, [ExistingPeriodicWorkPolicy.KEEP]
 *   (re-enqueueing never duplicates or resets the timer).
 * - Constraints: network connected.
 * - Resilient: each server is exported + sent inside its own try/catch,
 *   so one server's failure never aborts the others; failures are picked
 *   up again on the next run. doWork never throws: only a total failure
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
        val servers = try {
            repo.getAllServers()
        } catch (e: IOException) {
            return Result.retry()
        } catch (e: Exception) {
            Log.w(TAG, "auto-backup: cannot list servers", e)
            return Result.failure()
        }
        val outcomes = mutableListOf<ServerBackupOutcome>()
        for (server in servers) {
            val outcome = try {
                val json = repo.exportSingleServerBackup(server.id)
                if (json == null) {
                    ServerBackupOutcome(server.displayName, sentToChats = 0, networkError = false)
                } else {
                    sendServerBackup(server.displayName, json, settings)
                }
            } catch (e: IOException) {
                ServerBackupOutcome(server.displayName, sentToChats = 0, networkError = true)
            } catch (e: Exception) {
                Log.w(TAG, "auto-backup: ${server.displayName} failed", e)
                ServerBackupOutcome(server.displayName, sentToChats = 0, networkError = false)
            }
            outcomes += outcome
        }
        return decideWorkResult(outcomes)
    }

    companion object {
        const val TAG = "KHP-AutoBackup"
    }
}

/** Unique periodic-work name (stable — the UI wave uses it to cancel). */
const val AUTO_BACKUP_UNIQUE_WORK_NAME = "khp-auto-backup"

/** Enqueue the daily auto-backup (KEEP: never duplicates the schedule). */
@Suppress("DEPRECATION") // (long, TimeUnit) ctor avoids java.time on minSdk 24
fun scheduleAutoBackup(context: Context) {
    val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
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

/**
 * doWork's result from the per-server outcomes. Retry ONLY when nothing
 * was sent anywhere and at least one server hit a transient network error;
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
