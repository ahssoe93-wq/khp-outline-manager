package com.khp.outline.manager.worker

import android.content.Context
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.khp.outline.manager.App
import com.khp.outline.manager.data.alertNotificationId
import com.khp.outline.manager.data.postRenewalConfirmation
import com.khp.outline.manager.domain.AlertKind
import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.KeyPresets
import com.khp.outline.manager.domain.PendingAlert
import com.khp.outline.manager.domain.plainKeyName
import com.khp.outline.manager.widget.refreshKhpWidget

/**
 * v1.0.18 (item 10): renew a key from its expiring-soon notification
 * ("Renew 1M"). The renewal mirrors the Edit dialog's renewal
 * ([com.khp.outline.manager.MainViewModel.saveKeyEdit] with a 1M
 * preset): the GB limit is set FRESH from the user's 1M preset
 * (fallback 400 GB / 4,000 Ks), expiry extends from the OLD expiry
 * (or from today when it already passed) via
 * [ExpiryInput.renewalExpiryEpochMs], and the renewal is recorded as
 * a sale — unless it is an unpaid credit key (then the sale lands on
 * Paid, like any credit key).
 *
 * Failure is all-or-nothing: if the server cannot be reached for the
 * GB limit, NOTHING is recorded — no half renewal, no phantom sale —
 * and the confirmation notification says the renewal failed. A key
 * that is gone (deleted) simply clears the stale alert. The worker
 * always returns success: a renewal is a user action, never retried
 * by WorkManager (a retry could renew twice).
 */
class RenewKeyWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val serverId = inputData.getString(RenewKeyReceiver.EXTRA_SERVER_ID)
            ?: return Result.success()
        val keyId = inputData.getString(RenewKeyReceiver.EXTRA_KEY_ID)
            ?: return Result.success()
        val kind = runCatching {
            AlertKind.valueOf(inputData.getString(RenewKeyReceiver.EXTRA_KIND) ?: "")
        }.getOrNull()
        val app = applicationContext as? App ?: return Result.success()
        val key = app.db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId }
        // The key is gone — clear the stale expiring alert, if any.
        if (key == null) {
            if (kind != null) {
                NotificationManagerCompat.from(applicationContext).cancel(
                    alertNotificationId(PendingAlert(serverId, keyId, "", kind)),
                )
            }
            return Result.success()
        }
        val alert = PendingAlert(
            serverId = serverId,
            keyId = keyId,
            keyName = plainKeyName(key.name),
            kind = kind ?: AlertKind.ExpiringToday,
        )
        // The user's 1M preset; fallback = the standard 1M plan.
        val preset = KeyPresets.load(applicationContext).firstOrNull { it.months == 1 }
            ?: KeyPreset(months = 1, gb = 400, priceKs = 4000)
        val now = System.currentTimeMillis()
        val okLimit = runCatching {
            app.repository.setDataLimit(serverId, keyId, preset.gb)
        }.getOrDefault(false)
        if (!okLimit) {
            postRenewalConfirmation(applicationContext, alert, null, success = false)
            return Result.success()
        }
        val newExpiry = ExpiryInput.renewalExpiryEpochMs(
            key.expiresAtEpochMs, preset.months, null, now,
        )
        app.repository.updateKeyMeta(
            serverId, keyId,
            isCredit = key.isCredit,
            priceKs = preset.priceKs,
            paidAtEpochMs = key.paidAtEpochMs,
            expiresAtEpochMs = newExpiry,
        )
        // Unpaid credit renewal: no sale yet — it lands on Paid.
        if (!key.isCredit) {
            app.repository.recordRenewal(
                serverId, keyId,
                termMonths = preset.months,
                priceKs = preset.priceKs,
            )
        }
        runCatching { app.repository.refreshServer(serverId) }
        refreshKhpWidget(applicationContext)
        // v1.0.18 (item 6): a renewal is a key change — queue the
        // batched backup send.
        requestKeyChangeBackup(applicationContext)
        postRenewalConfirmation(applicationContext, alert, newExpiry, success = true)
        return Result.success()
    }
}
