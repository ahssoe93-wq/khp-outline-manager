package com.khp.outline.manager.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.khp.outline.manager.App
import com.khp.outline.manager.data.encryptedBackupSecretsFor
import com.khp.outline.manager.data.loadAutoBackupSettings
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * v1.0.18 (item 6): backup on key change — after every key create /
 * delete / renew / move, send the backup files automatically.
 *
 * Batching: [requestKeyChangeBackup] enqueues a unique one-time work
 * with a 2-minute delay and REPLACE policy, so rapid changes collapse
 * into ONE send 2 minutes after the LAST change — Telegram is never
 * flooded. The files carry `_CHANGE` in their names (and captions),
 * so they never mix with the daily backups.
 *
 * Offline: this worker has NO network constraint — when there is no
 * connection it simply returns success WITHOUT sending (the next
 * daily backup covers the change). It never retries: the daily run is
 * the fallback, and a retry loop would spam. It also never touches
 * the daily health stamps (last sent / last failed stay daily-only).
 *
 * The ViewModel calls [requestKeyChangeBackup] after a successful
 * key mutation; the worker itself re-checks the toggle, so a disabled
 * toggle never sends even if a stale work is pending.
 */
class KeyChangeBackupWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = try {
            loadAutoBackupSettings(applicationContext)
        } catch (e: Exception) {
            Log.w(TAG, "key-change backup: cannot load settings", e)
            return Result.success()
        }
        if (!settings.enabled || !settings.backupOnKeyChange) return Result.success()
        if (settings.sendTargets().isEmpty()) return Result.success()
        val app = applicationContext as? App ?: return Result.success()
        val fullServers = try {
            app.repository.buildFullBackup().first
        } catch (e: IOException) {
            // Offline (or a transient read error): the next daily
            // backup covers it — never retry from here.
            return Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "key-change backup: cannot build backup", e)
            return Result.success()
        }
        val runTimestamp = System.currentTimeMillis()
        val secrets = encryptedBackupSecretsFor(settings)
        sendAllServerBackups(
            fullServers, settings, runTimestamp,
            backupSecrets = secrets, changeBackup = true,
        )
        return Result.success()
    }

    companion object {
        const val TAG = "KHP-KeyChangeBackup"
    }
}

/** Unique one-time-work name for the batched key-change backup. */
const val KEY_CHANGE_BACKUP_UNIQUE_WORK_NAME = "khp-key-change-backup"

/** v1.0.18 (item 6): the batching wait after a key change — 2 minutes. */
const val KEY_CHANGE_BACKUP_DELAY_MINUTES = 2L

/**
 * Queue a backup send 2 minutes from now (batched: each new key
 * change replaces the pending work, so the send lands 2 minutes
 * after the LAST change). No-op when the daily backup is off, the
 * key-change toggle is off, or no bot is configured. Safe to call
 * from the main thread — the settings load is small, and the enqueue
 * itself is cheap; callers in the ViewModel run it on IO anyway.
 */
fun requestKeyChangeBackup(context: Context) {
    val settings = try {
        loadAutoBackupSettings(context)
    } catch (e: Exception) {
        return
    }
    if (!settings.enabled || !settings.backupOnKeyChange) return
    if (settings.sendTargets().isEmpty()) return
    val request = OneTimeWorkRequestBuilder<KeyChangeBackupWorker>()
        .setInitialDelay(KEY_CHANGE_BACKUP_DELAY_MINUTES, TimeUnit.MINUTES)
        .build()
    WorkManager.getInstance(context).enqueueUniqueWork(
        KEY_CHANGE_BACKUP_UNIQUE_WORK_NAME,
        ExistingWorkPolicy.REPLACE,
        request,
    )
}
