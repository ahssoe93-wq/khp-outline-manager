package com.khp.outline.manager

import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.domain.RestorePlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.3 restore planner: match by password, never by name or id. */
class RestorePlanTest {

    private fun backupKey(
        name: String,
        password: String,
        limit: Long? = 400_000_000_000L,
    ) = BackupCodec.FullBackupKey(
        name = name,
        password = password,
        dataLimitBytes = limit,
        expiresAtEpochMs = null,
        isCredit = false,
        priceKs = null,
        paidAtEpochMs = null,
    )

    @Test
    fun samePasswordSameNameSameLimitIsSkip() {
        val plan = RestorePlan.plan(
            existing = listOf(RestorePlan.ExistingKey("0", "Alice", "pw-1", 400_000_000_000L)),
            backup = listOf(backupKey("Alice", "pw-1")),
        )
        assertEquals(1, plan.size)
        assertTrue(plan[0] is RestorePlan.Action.Skip)
    }

    @Test
    fun samePasswordDifferentNameIsUpdateWithRename() {
        val plan = RestorePlan.plan(
            existing = listOf(RestorePlan.ExistingKey("0", "OldName", "pw-1", 400_000_000_000L)),
            backup = listOf(backupKey("Alice", "pw-1")),
        )
        val action = plan[0] as RestorePlan.Action.Update
        assertEquals("0", action.keyId)
        assertTrue(action.rename)
        assertTrue(!action.setLimit)
    }

    @Test
    fun samePasswordDifferentLimitIsUpdateWithLimit() {
        val plan = RestorePlan.plan(
            existing = listOf(RestorePlan.ExistingKey("0", "Alice", "pw-1", null)),
            backup = listOf(backupKey("Alice", "pw-1")),
        )
        val action = plan[0] as RestorePlan.Action.Update
        assertTrue(!action.rename)
        assertTrue(action.setLimit)
    }

    @Test
    fun unknownPasswordIsCreate() {
        val plan = RestorePlan.plan(
            existing = listOf(RestorePlan.ExistingKey("0", "Alice", "pw-1", 400_000_000_000L)),
            backup = listOf(backupKey("Bob", "pw-2")),
        )
        assertTrue(plan[0] is RestorePlan.Action.Create)
    }

    @Test
    fun blankBackupPasswordIsCreate() {
        val plan = RestorePlan.plan(
            existing = listOf(RestorePlan.ExistingKey("0", "Alice", "pw-1", 400_000_000_000L)),
            backup = listOf(backupKey("Alice", "")),
        )
        assertTrue(plan[0] is RestorePlan.Action.Create)
    }

    @Test
    fun sameNameDifferentPasswordIsCreateNotUpdate() {
        // Names collide, passwords differ: the backup key is a DIFFERENT key.
        val plan = RestorePlan.plan(
            existing = listOf(RestorePlan.ExistingKey("0", "Alice", "pw-1", 400_000_000_000L)),
            backup = listOf(backupKey("Alice", "pw-9")),
        )
        assertTrue(plan[0] is RestorePlan.Action.Create)
    }
}
