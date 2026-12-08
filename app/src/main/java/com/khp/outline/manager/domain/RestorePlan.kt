package com.khp.outline.manager.domain

import com.khp.outline.manager.data.BackupCodec

/**
 * Pure planner for full-key restore (v1.0.3). Given the keys that already
 * exist on a server (matched by their Shadowsocks password, which is the
 * identity that makes old customer links work) and the keys in a backup,
 * decide what to do with each backup key.
 *
 * - Same password + same name + same limit -> [Skip] (nothing server-side;
 *   local meta — expiry/credit/price — is still synced by the executor).
 * - Same password but name or limit differs -> [Update].
 * - No key with that password -> [Create] with the backup's password.
 *
 * Backup keys whose password is blank cannot be matched; they are always
 * created fresh (the server will pick a new password).
 */
object RestorePlan {

    data class ExistingKey(
        val keyId: String,
        val name: String,
        val password: String?,
        val dataLimitBytes: Long?,
    )

    sealed interface Action {
        data class Create(val backup: BackupCodec.FullBackupKey) : Action
        data class Update(
            val keyId: String,
            val backup: BackupCodec.FullBackupKey,
            val rename: Boolean,
            val setLimit: Boolean,
        ) : Action

        data class Skip(val keyId: String, val backup: BackupCodec.FullBackupKey) : Action
    }

    fun plan(
        existing: List<ExistingKey>,
        backup: List<BackupCodec.FullBackupKey>,
    ): List<Action> {
        val byPassword = existing
            .filter { !it.password.isNullOrBlank() }
            .associateBy { it.password!! }
        return backup.map { b ->
            val match = if (b.password.isBlank()) null else byPassword[b.password]
            when {
                match == null -> Action.Create(b)
                match.name != b.name || match.dataLimitBytes != b.dataLimitBytes ->
                    Action.Update(match.keyId, b, match.name != b.name, match.dataLimitBytes != b.dataLimitBytes)
                else -> Action.Skip(match.keyId, b)
            }
        }
    }
}
