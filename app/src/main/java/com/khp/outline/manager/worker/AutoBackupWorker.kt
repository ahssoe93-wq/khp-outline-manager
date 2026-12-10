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
import com.khp.outline.manager.PREFS_LAST_BACKUP_SENT_AT_MS
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.BackupSecrets
import com.khp.outline.manager.data.TelegramSender
import com.khp.outline.manager.data.encryptedBackupSecretsFor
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
        // v1.0.18 (item 3): lock the bot entries into every file of
        // this run with the backup password (null = no password set,
        // files export exactly as before).
        val secrets = encryptedBackupSecretsFor(settings)
        val outcomes = sendAllServerBackups(fullServers, settings, runTimestamp, backupSecrets = secrets)
        // v1.0.17 (item 4): the Settings health warning reads these —
        // a run that sent anything stamps "last sent" (and clears a
        // previous failure); a run that sent nothing at all stamps
        // "last failed". Both live in "khp_prefs", next to the manual
        // Backup-now stamp the ViewModel writes.
        recordAutoBackupOutcome(applicationContext, outcomes, runTimestamp)
        return decideWorkResult(outcomes)
    }

    companion object {
        const val TAG = "KHP-AutoBackup"
    }
}

/** Unique periodic-work name for the FIRST daily backup (stable — the UI wave uses it to cancel). */
const val AUTO_BACKUP_UNIQUE_WORK_NAME = "khp-auto-backup"

/**
 * v1.0.17 (item 2): unique periodic-work name for the SECOND daily
 * backup (Time 2). A separate unique work per time — WorkManager has
 * one schedule per unique name, so two times need two works.
 */
const val AUTO_BACKUP_UNIQUE_WORK_NAME_2 = "khp-auto-backup-2"

/**
 * v1.0.17 (item 4): last FAILED daily auto-backup run, in
 * SharedPreferences "khp_prefs" (ms epoch; 0 / absent = never
 * failed). The Settings warning shows when this is newer than the
 * last successful send. Written by the worker ([recordAutoBackupOutcome])
 * and by the manual Backup-now path on failure.
 */
const val PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS = "last_auto_backup_failed_at_ms"

/**
 * v1.0.17 (item 4): record one auto-backup run's outcome in
 * "khp_prefs". Any file sent = success: stamp "last sent" and clear
 * a previous failure. Nothing sent at all (and at least one file was
 * attempted) = failure: stamp "last failed". An empty outcome list
 * (no servers) records nothing.
 */
fun recordAutoBackupOutcome(
    context: Context,
    outcomes: List<ServerBackupOutcome>,
    nowMs: Long = System.currentTimeMillis(),
) {
    if (outcomes.isEmpty()) return
    val prefs = context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
    if (outcomes.any { it.sentToChats > 0 }) {
        prefs.edit()
            .putLong(PREFS_LAST_BACKUP_SENT_AT_MS, nowMs)
            .remove(PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS)
            .apply()
    } else {
        prefs.edit().putLong(PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS, nowMs).apply()
    }
}

/**
 * v1.0.17 (item 2): the daily backup hours to schedule, in order —
 * Time 1 always (default 09:00), Time 2 only when the user has set
 * it (null = unset = one send a day). Pure / unit-testable.
 */
fun backupHours(settings: AutoBackupSettings): List<Int> =
    listOfNotNull(settings.backupHour, settings.backupHour2)

/**
 * v1.0.18 (item 2): the daily backup TIMES to schedule, in order —
 * (hour, minute) pairs. Time 1 always, Time 2 only when set.
 * Pure / unit-testable.
 */
fun backupTimes(settings: AutoBackupSettings): List<Pair<Int, Int>> =
    listOfNotNull(
        settings.backupHour to settings.backupMinute,
        settings.backupHour2?.let { it to (settings.backupMinute2 ?: 0) },
    )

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
fun millisUntilNextBackupHour(hour: Int, nowMs: Long): Long =
    millisUntilNextBackupTime(hour, 0, nowMs)

/**
 * v1.0.18 (item 2): millis from [nowMs] until the next occurrence of
 * [hour]:[minute] local time. Same strictly-in-the-future rule as
 * [millisUntilNextBackupHour]; out-of-range values are clamped
 * (hour 0-23, minute 0-59). Pure / unit-testable.
 */
fun millisUntilNextBackupTime(hour: Int, minute: Int, nowMs: Long): Long {
    val h = hour.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    val target = java.util.Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(java.util.Calendar.HOUR_OF_DAY, h)
        set(java.util.Calendar.MINUTE, m)
        set(java.util.Calendar.SECOND, 0)
        set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    val next = if (target <= nowMs) target + 24L * 60 * 60 * 1000 else target
    return next - nowMs
}

/**
 * Enqueue the daily auto-backup (KEEP: never duplicates the schedule).
 * The first run lands on the next [hour]:[minute] local time, then every
 * 24h after that. No-arg callers get the default hour. [workName]
 * picks the slot: Time 1 uses [AUTO_BACKUP_UNIQUE_WORK_NAME], Time 2
 * uses [AUTO_BACKUP_UNIQUE_WORK_NAME_2].
 */
@Suppress("DEPRECATION") // (long, TimeUnit) ctor avoids java.time on minSdk 24
fun scheduleAutoBackup(
    context: Context,
    hour: Int = DEFAULT_BACKUP_HOUR,
    workName: String = AUTO_BACKUP_UNIQUE_WORK_NAME,
    minute: Int = 0,
) {
    val request = PeriodicWorkRequestBuilder<AutoBackupWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(
            millisUntilNextBackupTime(hour, minute, System.currentTimeMillis()),
            TimeUnit.MILLISECONDS,
        )
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build(),
        )
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        workName,
        ExistingPeriodicWorkPolicy.KEEP,
        request,
    )
}

/**
 * v1.0.17 (item 2): enqueue BOTH daily backups from [settings] —
 * Time 1 always, Time 2 only when set (unset = one send a day).
 * Each slot is its own unique work, so one slot never disturbs the
 * other.
 */
fun scheduleAutoBackups(context: Context, settings: AutoBackupSettings) {
    scheduleAutoBackup(
        context, settings.backupHour, AUTO_BACKUP_UNIQUE_WORK_NAME,
        settings.backupMinute,
    )
    settings.backupHour2?.let { hour2 ->
        scheduleAutoBackup(
            context, hour2, AUTO_BACKUP_UNIQUE_WORK_NAME_2,
            settings.backupMinute2 ?: 0,
        )
    }
}

/**
 * v1.0.16 (Phase 2, item 2): move the daily backup to a new hour.
 * KEEP alone would ignore the new request while the old work still
 * exists, so the old work is cancelled first and the new request is
 * then enqueued with KEEP (still a single unique work, never a
 * duplicate). The next run lands on the next [hour]:00. [workName]
 * picks the slot (default Time 1).
 */
fun rescheduleAutoBackup(
    context: Context,
    hour: Int,
    workName: String = AUTO_BACKUP_UNIQUE_WORK_NAME,
    minute: Int = 0,
) {
    cancelAutoBackupWork(context, workName)
    scheduleAutoBackup(context, hour, workName, minute)
}

/**
 * v1.0.17 (item 2): re-enqueue BOTH daily backups from [settings]
 * (e.g. after the toggle is flipped back on): cancel every slot,
 * then schedule Time 1 and Time 2 (when set) fresh.
 */
fun rescheduleAutoBackups(context: Context, settings: AutoBackupSettings) {
    cancelAutoBackup(context)
    scheduleAutoBackups(context, settings)
}

/** Cancel one auto-backup slot by its unique work name. */
fun cancelAutoBackupWork(context: Context, workName: String) {
    WorkManager.getInstance(context).cancelUniqueWork(workName)
}

/** v1.0.17 (item 2): cancel the second daily backup (Time 2) only. */
fun cancelAutoBackupSecond(context: Context) {
    cancelAutoBackupWork(context, AUTO_BACKUP_UNIQUE_WORK_NAME_2)
}

/** Cancel the daily auto-backup (BOTH slots). */
fun cancelAutoBackup(context: Context) {
    cancelAutoBackupWork(context, AUTO_BACKUP_UNIQUE_WORK_NAME)
    cancelAutoBackupWork(context, AUTO_BACKUP_UNIQUE_WORK_NAME_2)
}

/** Caption for a server's backup file: `🤎<ServerName>_<YYYY-MM-DD_HH-MM>`. */
fun autoBackupCaption(
    serverName: String,
    timestampMs: Long,
    /**
     * v1.0.18 (item 6): on-key-change files carry `_CHANGE` in the
     * caption too (`🤎<Server>_CHANGE_<ts>`), so they are easy to tell
     * apart in Telegram as well as by filename.
     */
    changeBackup: Boolean = false,
): String =
    if (changeBackup) "🤎${serverName}_CHANGE_${BackupCodec.backupTimestamp(timestampMs)}"
    else "🤎${serverName}_${BackupCodec.backupTimestamp(timestampMs)}"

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
    /**
     * v1.0.18 (item 6): an on-key-change send — the filename carries
     * `_CHANGE` (see [BackupCodec.backupChangeFileName]) and so does
     * the caption, so it never mixes with the daily backups.
     * Kept BEFORE [send] so tests can pass the fake sender as a
     * trailing lambda.
     */
    changeBackup: Boolean = false,
    send: ((chatId: String, bytes: ByteArray, fileName: String, caption: String) -> TelegramSender.TelegramSendResult)? = null,
): ServerBackupOutcome {
    val bytes = json.toByteArray(Charsets.UTF_8)
    val fileName = if (changeBackup) BackupCodec.backupChangeFileName(serverName, timestampMs)
    else BackupCodec.backupFileName(serverName, timestampMs)
    val caption = autoBackupCaption(serverName, timestampMs, changeBackup)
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
fun combinedBackupFileName(timestampMs: Long, changeBackup: Boolean = false): String =
    if (changeBackup) BackupCodec.backupChangeFileName(COMBINED_BACKUP_SERVER_NAME, timestampMs)
    else BackupCodec.backupFileName(COMBINED_BACKUP_SERVER_NAME, timestampMs)

/** v1.0.12: caption for the combined all-servers backup file. */
fun combinedBackupCaption(timestampMs: Long, changeBackup: Boolean = false): String =
    autoBackupCaption(COMBINED_BACKUP_SERVER_NAME, timestampMs, changeBackup)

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
    changeBackup: Boolean = false,
    send: ((chatId: String, bytes: ByteArray, fileName: String, caption: String) -> TelegramSender.TelegramSendResult)? = null,
): ServerBackupOutcome =
    sendServerBackup(
        COMBINED_BACKUP_SERVER_NAME, json, settings, timestampMs,
        changeBackup = changeBackup, send = send,
    )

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
    /**
     * v1.0.18 (item 3): the password-locked bot entries, written into
     * every file of this run (null = no secrets in the files).
     */
    backupSecrets: BackupSecrets.Encrypted? = null,
    /**
     * v1.0.18 (item 6): an on-key-change run — every filename and
     * caption carries `_CHANGE`.
     */
    changeBackup: Boolean = false,
    // [send] stays LAST so tests can pass the fake sender as a
    // trailing lambda.
    send: ((chatId: String, bytes: ByteArray, fileName: String, caption: String) -> TelegramSender.TelegramSendResult)? = null,
): List<ServerBackupOutcome> {
    val outcomes = mutableListOf<ServerBackupOutcome>()
    for (server in fullServers) {
        val outcome = try {
            val json = BackupCodec.exportSingleServer(server, backupSecrets)
            sendServerBackup(
                server.name, json, settings, timestampMs,
                changeBackup = changeBackup, send = send,
            )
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
            val json = BackupCodec.exportFull(fullServers, backupSecrets)
            sendCombinedBackup(
                json, settings, timestampMs,
                changeBackup = changeBackup, send = send,
            )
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
