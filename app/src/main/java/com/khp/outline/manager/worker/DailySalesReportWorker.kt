package com.khp.outline.manager.worker

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.khp.outline.manager.App
import com.khp.outline.manager.data.TelegramSender
import com.khp.outline.manager.data.loadAutoBackupSettings
import com.khp.outline.manager.domain.dailySalesReportText
import com.khp.outline.manager.domain.dayStartMs
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * v1.0.18 (item 8): the daily sales report — at 00:00 the worker
 * reports the JUST-CLOSED day (yesterday) as a Telegram TEXT message
 * to every configured bot:
 *
 *   Dec 11 sales
 *   5 keys • 32,000 Ks
 *   SG: 2 keys • JP: 2 keys • TH: 1 key
 *   Credit unpaid: 1 key • 10,000 Ks
 *
 * No message on a zero-sale day. Best-effort: a send failure returns
 * success (no retry — a 00:00 retry loop would spam, and the sales
 * themselves stay in the ledger for the next report). The worker
 * re-checks the toggle on every run, so turning it off stops the next
 * report even if the work is still enqueued.
 */
class DailySalesReportWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = try {
            loadAutoBackupSettings(applicationContext)
        } catch (e: Exception) {
            Log.w(TAG, "sales report: cannot load settings", e)
            return Result.success()
        }
        if (!settings.enabled || !settings.dailySalesReport) return Result.success()
        val targets = settings.sendTargets()
        if (targets.isEmpty()) return Result.success()
        val app = applicationContext as? App ?: return Result.success()
        val nowMs = System.currentTimeMillis()
        val yesterdayStart = dayStartMs(nowMs) - DAY_MS
        val text = try {
            val sales = app.repository.getSalesForDayAllServers(yesterdayStart)
            val servers = app.repository.getAllServers()
            val serverNames = servers.associate { it.id to it.displayName }
            val unpaid = app.repository.getAllKeys()
                .filter { it.isCredit && it.paidAtEpochMs == null }
            dailySalesReportText(
                dayStartMs = yesterdayStart,
                sales = sales,
                serverNames = serverNames,
                unpaidCreditCount = unpaid.size,
                unpaidCreditKs = unpaid.sumOf { it.priceKs ?: 0L },
            )
        } catch (e: Exception) {
            Log.w(TAG, "sales report: cannot build the message", e)
            return Result.success()
        }
        // Null = a zero-sale day: nothing is sent.
        if (text == null) return Result.success()
        for ((token, chatId) in targets) {
            val result = try {
                TelegramSender.sendMessage(token, chatId, text)
            } catch (e: Exception) {
                TelegramSender.TelegramSendResult.NetworkError
            }
            if (result != TelegramSender.TelegramSendResult.Success) {
                Log.w(TAG, "sales report: send failed for one bot ($result)")
            }
        }
        return Result.success()
    }

    companion object {
        const val TAG = "KHP-DailySalesReport"
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}

/** Unique periodic-work name for the midnight sales report. */
const val DAILY_SALES_REPORT_UNIQUE_WORK_NAME = "khp-daily-sales-report"

/**
 * Milliseconds from [nowMs] until the next 00:00 (device-local). The
 * result is always strictly in the future: at exactly midnight it is a
 * full 24 hours, never 0.
 */
fun millisUntilNextMidnight(nowMs: Long = System.currentTimeMillis()): Long {
    val cal = Calendar.getInstance().apply {
        timeInMillis = nowMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
        add(Calendar.DAY_OF_MONTH, 1)
    }
    return cal.timeInMillis - nowMs
}

/**
 * Schedule the midnight sales report: a 24-hour periodic work whose
 * first run lands at the next 00:00. UPDATE policy keeps a single
 * schedule when the toggle is flipped on again.
 */
fun scheduleDailySalesReport(context: Context) {
    val request = PeriodicWorkRequestBuilder<DailySalesReportWorker>(24, TimeUnit.HOURS)
        .setInitialDelay(millisUntilNextMidnight(), TimeUnit.MILLISECONDS)
        .build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(
        DAILY_SALES_REPORT_UNIQUE_WORK_NAME,
        ExistingPeriodicWorkPolicy.UPDATE,
        request,
    )
}

/** Cancel the midnight sales report (toggle off / daily backup off). */
fun cancelDailySalesReport(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(DAILY_SALES_REPORT_UNIQUE_WORK_NAME)
}
