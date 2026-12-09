package com.khp.outline.manager

import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.domain.computeServerStats
import com.khp.outline.manager.domain.isDuplicateKeyName
// restoreSelectedServerId / lastBackupSentAtFromStored live in this
// same package (top-level in MainViewModel.kt) — no import needed.
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.15 items 8, 11, 12, 13: server stats (compute only), duplicate
 * key-name check (check only), restore-last-server + backup last-sent
 * persistence in MainViewModel.
 *
 * The ViewModel itself needs Android (Application / SharedPreferences),
 * and this project has no Robolectric — so what is pinned here is the
 * pure part (the two domain functions + the two restore helpers) plus
 * source inspection of the ViewModel wiring, in the V1014 style.
 * Item 10 (Renew) needs NO ViewModel change: the Edit dialog already
 * carries the renewal plan and [MainViewModel.saveKeyEdit] already
 * takes a renewalPreset — the last test pins that down.
 */
class V1015ItemsTest {

    // ------------------------------------------------------------ strings ---

    private fun stringsFile(locale: String): File {
        val candidates = listOf(
            File("src/main/res/values$locale/strings.xml"),
            File("app/src/main/res/values$locale/strings.xml"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("strings.xml not found for locale '$locale'", found != null)
        return found!!
    }

    private fun stringNames(file: File): Set<String> {
        val text = file.readText()
        val strings = Regex("""<string name="([^"]+)"""").findAll(text).map { it.groupValues[1] }
        val plurals = Regex("""<plurals name="([^"]+)"""").findAll(text).map { it.groupValues[1] }
        return (strings + plurals).toSet()
    }

    private fun stringValue(file: File, name: String): String {
        val text = file.readText()
        val match = Regex("""<string name="$name">(.*?)</string>""").find(text)
        assertTrue("string '$name' missing in ${file.path}", match != null)
        return match!!.groupValues[1]
    }

    @Test
    fun `EN and MY string-name sets stay identical`() {
        assertEquals(stringNames(stringsFile("")), stringNames(stringsFile("-my")))
    }

    @Test
    fun `v1015 strings exist with exact values in both locales`() {
        // English-only app now: the MY file carries the same English text.
        for (file in listOf(stringsFile(""), stringsFile("-my"))) {
            assertEquals("OFF", stringValue(file, "off_badge"))
            assertEquals("Renew", stringValue(file, "renew_key"))
            assertEquals("Last sent: %1\$s", stringValue(file, "backup_last_sent"))
            assertEquals("Never sent yet", stringValue(file, "backup_never_sent"))
            assertEquals(
                "A key named \\\"%1\$s\\\" already exists on this server. Create anyway?",
                stringValue(file, "duplicate_key_warning"),
            )
            assertEquals("+ Add preset", stringValue(file, "add_preset"))
            assertEquals(
                "Active: %1\$d keys   Expired: %2\$d keys   Usage: %3\$s",
                stringValue(file, "server_stats"),
            )
        }
    }

    // ------------------------------------------------------------ sources ---

    private fun viewModelSource(): String {
        val candidates = listOf(
            File("src/main/java/com/khp/outline/manager/MainViewModel.kt"),
            File("app/src/main/java/com/khp/outline/manager/MainViewModel.kt"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("MainViewModel.kt not found", found != null)
        return found!!.readText()
    }

    private fun mainActivitySource(): String {
        val candidates = listOf(
            File("src/main/java/com/khp/outline/manager/MainActivity.kt"),
            File("app/src/main/java/com/khp/outline/manager/MainActivity.kt"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("MainActivity.kt not found", found != null)
        return found!!.readText()
    }

    /** Source of one function, from its declaration to the next top-level fun. */
    private fun functionSource(source: String, startMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("'$startMarker' not found", start >= 0)
        val end = source.indexOf("\n    fun ", start + startMarker.length)
        return if (end > start) source.substring(start, end) else source.substring(start)
    }

    // ------------------------------------------- item 11: server stats ---

    private val nowMs = 1_000_000L

    private fun key(
        id: String,
        traffic: Long? = 0L,
        limit: Long? = null,
        expires: Long? = null,
    ) = KeyEntity("s1", id, "Key-$id", "ss://x", traffic, limit, expires, updatedAt = 0L)

    @Test
    fun `empty server has zero active, zero expired, zero traffic`() {
        val stats = computeServerStats(emptyList(), nowMs)
        assertEquals(0, stats.active)
        assertEquals(0, stats.expired)
        assertEquals(0L, stats.totalTrafficBytes)
    }

    @Test
    fun `keys with no expiry and no limit are all active and traffic sums`() {
        val stats = computeServerStats(
            listOf(key("1", traffic = 100L), key("2", traffic = 250L), key("3", traffic = null)),
            nowMs,
        )
        assertEquals(3, stats.active)
        assertEquals(0, stats.expired)
        // Null traffic counts as 0.
        assertEquals(350L, stats.totalTrafficBytes)
    }

    @Test
    fun `expiry in the past counts expired, expiry in the future does not`() {
        val stats = computeServerStats(
            listOf(key("1", expires = nowMs - 1), key("2", expires = nowMs + 1)),
            nowMs,
        )
        assertEquals(1, stats.active)
        assertEquals(1, stats.expired)
    }

    @Test
    fun `expiry exactly at now is not expired yet`() {
        val stats = computeServerStats(listOf(key("1", expires = nowMs)), nowMs)
        assertEquals(1, stats.active)
        assertEquals(0, stats.expired)
    }

    @Test
    fun `traffic at the limit counts expired, just under does not`() {
        val stats = computeServerStats(
            listOf(
                key("1", traffic = 400L, limit = 400L),
                key("2", traffic = 399L, limit = 400L),
                key("3", traffic = 401L, limit = 400L),
            ),
            nowMs,
        )
        assertEquals(1, stats.active)
        assertEquals(2, stats.expired)
    }

    @Test
    fun `a key expired both ways counts once`() {
        val stats = computeServerStats(
            listOf(key("1", traffic = 500L, limit = 400L, expires = nowMs - 1)),
            nowMs,
        )
        assertEquals(0, stats.active)
        assertEquals(1, stats.expired)
    }

    @Test
    fun `limit zero counts expired per the spec (traffic 0 reaches a 0 limit)`() {
        // A disabled key (server limit 0) reads as expired by the
        // traffic >= limit rule — that is the specified rule, not a
        // special case; the UI shows the OFF badge for it separately.
        val stats = computeServerStats(listOf(key("1", traffic = 0L, limit = 0L)), nowMs)
        assertEquals(0, stats.active)
        assertEquals(1, stats.expired)
    }

    @Test
    fun `mixed server splits active and expired and sums all traffic`() {
        val stats = computeServerStats(
            listOf(
                key("1", traffic = 10L),
                key("2", traffic = 20L, expires = nowMs - 1000),
                key("3", traffic = 30L, limit = 30L),
                key("4", traffic = null, expires = nowMs + 1000),
            ),
            nowMs,
        )
        assertEquals(2, stats.active)
        assertEquals(2, stats.expired)
        assertEquals(60L, stats.totalTrafficBytes)
    }

    // --------------------------------------- item 12: duplicate names ---

    @Test
    fun `exact name match is a duplicate`() {
        assertTrue(isDuplicateKeyName("FOK-SG", listOf("FOK-SG", "Other")))
    }

    @Test
    fun `match is case-insensitive and ignores surrounding spaces`() {
        assertTrue(isDuplicateKeyName("  fok-sg ", listOf("FOK-SG")))
        assertTrue(isDuplicateKeyName("FOK-SG", listOf("  fok-sg  ")))
    }

    @Test
    fun `the _Exp_ suffix is stripped on both sides before comparing`() {
        assertTrue(isDuplicateKeyName("FOK-SG_Exp_9_3_2027", listOf("FOK-SG")))
        assertTrue(isDuplicateKeyName("FOK-SG", listOf("FOK-SG_Exp_9_3_2027")))
        assertTrue(
            isDuplicateKeyName("FOK-SG_Exp_9_3_2027", listOf("FOK-SG_Exp_1_1_2028")),
        )
    }

    @Test
    fun `different names are not duplicates, even with a shared prefix`() {
        assertFalse(isDuplicateKeyName("FOK-SG", listOf("FOK-SG2", "FOK")))
        assertFalse(isDuplicateKeyName("FOK-SG", emptyList()))
    }

    @Test
    fun `a blank name is never a duplicate`() {
        assertFalse(isDuplicateKeyName("", listOf("FOK-SG")))
        assertFalse(isDuplicateKeyName("   ", listOf("FOK-SG")))
    }

    // --------------------------------- items 8 and 13: restore helpers ---

    @Test
    fun `restore keeps a stored id that still exists`() {
        assertEquals("s2", restoreSelectedServerId("s2", listOf("s1", "s2")))
    }

    @Test
    fun `restore forgets a stored id that no longer exists`() {
        assertNull(restoreSelectedServerId("gone", listOf("s1", "s2")))
        assertNull(restoreSelectedServerId("gone", emptyList()))
    }

    @Test
    fun `restore with no stored id stays on All servers`() {
        assertNull(restoreSelectedServerId(null, listOf("s1")))
    }

    @Test
    fun `zero or negative stored backup time means never sent`() {
        assertNull(lastBackupSentAtFromStored(0L))
        assertNull(lastBackupSentAtFromStored(-5L))
    }

    @Test
    fun `a positive stored backup time is the last-sent time`() {
        assertEquals(1_700_000_000_000L, lastBackupSentAtFromStored(1_700_000_000_000L))
    }

    // ------------------------------ items 8 and 13: ViewModel wiring ---

    @Test
    fun `selectServer persists the id and clears it for All servers`() {
        val source = viewModelSource()
        val select = functionSource(source, "fun selectServer(serverId: String?)")
        assertTrue(select.contains("putString(PREFS_LAST_SELECTED_SERVER_ID, serverId)"))
        assertTrue(select.contains("remove(PREFS_LAST_SELECTED_SERVER_ID)"))
        assertTrue(select.contains("\"khp_prefs\""))
    }

    @Test
    fun `init restores the last server only after the list loads and only if it exists`() {
        val source = viewModelSource()
        assertTrue(source.contains("servers.first { it.isNotEmpty() }"))
        assertTrue(source.contains("restoreSelectedServerId(storedId, serverIds)"))
        // Restoring never overrides a selection already made.
        assertTrue(source.contains("if (_selectedServerId.value == null)"))
    }

    @Test
    fun `lastBackupSentAt flow is exposed and restored from prefs in init`() {
        val source = viewModelSource()
        assertTrue(source.contains("val lastBackupSentAt: StateFlow<Long?>"))
        assertTrue(source.contains("lastBackupSentAtFromStored(prefs.getLong(PREFS_LAST_BACKUP_SENT_AT_MS, 0L))"))
        assertTrue(source.contains("const val PREFS_LAST_BACKUP_SENT_AT_MS = \"last_backup_sent_at_ms\""))
    }

    @Test
    fun `backupNow stamps the time only on a successful send`() {
        val source = viewModelSource()
        val backup = functionSource(source, "fun backupNow()")
        // The stamp sits inside the success branch, ahead of the toast.
        val success = backup.indexOf("if (sentServers > 0)")
        val stamp = backup.indexOf("putLong(PREFS_LAST_BACKUP_SENT_AT_MS, now)")
        assertTrue(success >= 0 && stamp > success)
        assertTrue(backup.contains("_lastBackupSentAt.value = now"))
        // The failure branch has no stamp — a failed send never stamps.
        val failure = backup.indexOf("} else {", stamp)
        assertTrue(failure > stamp)
        assertFalse(backup.substring(failure).contains("PREFS_LAST_BACKUP_SENT_AT_MS"))
    }

    // -------------------------------------------------- item 10: Renew ---

    @Test
    fun `Renew needs no new ViewModel API - Edit dialog and saveKeyEdit already do renewals`() {
        // The Renew menu row only has to open the existing Edit dialog:
        // it already shows the renewal-plan presets...
        val activity = mainActivitySource()
        assertTrue(activity.contains("R.string.renewal_plan"))
        // ...and its save already passes the picked preset through to
        // saveKeyEdit, which extends the key in place and records the
        // renewal sale (renewalPreset != null branch).
        assertTrue(activity.contains("renewalPreset = renewalPreset"))
        val vm = viewModelSource()
        assertTrue(vm.contains("renewalPreset: KeyPreset? = null"))
        assertTrue(vm.contains("if (renewalPreset != null)"))
        assertTrue(vm.contains("repo.recordRenewal("))
    }
}
