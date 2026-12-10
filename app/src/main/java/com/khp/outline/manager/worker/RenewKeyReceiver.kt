package com.khp.outline.manager.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf

/**
 * v1.0.18 (item 10): the "Renew 1M" notification action — a tap fires
 * this receiver (not exported; explicit intents only, built by
 * [com.khp.outline.manager.data.postKeyAlertNotification]), which
 * enqueues one [RenewKeyWorker] run for that key. The work is unique
 * per key with KEEP, so a double-tap can never renew twice.
 */
class RenewKeyReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_RENEW_KEY) return
        val serverId = intent.getStringExtra(EXTRA_SERVER_ID) ?: return
        val keyId = intent.getStringExtra(EXTRA_KEY_ID) ?: return
        val kind = intent.getStringExtra(EXTRA_KIND) ?: return
        val request = OneTimeWorkRequestBuilder<RenewKeyWorker>()
            .setInputData(
                workDataOf(
                    EXTRA_SERVER_ID to serverId,
                    EXTRA_KEY_ID to keyId,
                    EXTRA_KIND to kind,
                ),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            "khp-renew-key/$serverId/$keyId",
            ExistingWorkPolicy.KEEP,
            request,
        )
    }

    companion object {
        const val ACTION_RENEW_KEY = "com.khp.outline.manager.RENEW_KEY"
        const val EXTRA_SERVER_ID = "serverId"
        const val EXTRA_KEY_ID = "keyId"

        /** [com.khp.outline.manager.domain.AlertKind] name — the confirmation replaces that exact notification. */
        const val EXTRA_KIND = "kind"
    }
}
