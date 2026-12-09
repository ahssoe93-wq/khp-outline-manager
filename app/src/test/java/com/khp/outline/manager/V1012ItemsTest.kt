package com.khp.outline.manager

import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.UnpaidCreditKey
import com.khp.outline.manager.domain.creditSaleRows
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.repository.KeyRow
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.12 items 2-5: real installed version in Settings About, full
 * names on credit rows, drawer labels, bulk select + delete.
 */
class V1012ItemsTest {

    private val presets = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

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
    fun `about_text carries no hardcoded version in either locale`() {
        // v1.0.12 item 2: the old "v1.0.7" in about_text went stale; the
        // Settings About now shows BuildConfig.VERSION_NAME instead.
        val en = stringValue(stringsFile(""), "about_text")
        val my = stringValue(stringsFile("-my"), "about_text")
        assertFalse("about_text still has a hardcoded version (EN)", en.contains("v1."))
        assertFalse("about_text still has a hardcoded version (MY)", my.contains("v1."))
        assertTrue(en.startsWith("KHP Outline Manager"))
        assertTrue(my.startsWith("KHP Outline Manager"))
    }

    @Test
    fun `daily_sales_paid label is exact in both locales`() {
        val expected = "Daily Sales ( Paid )"
        assertEquals(expected, stringValue(stringsFile(""), "daily_sales_paid"))
        assertEquals(expected, stringValue(stringsFile("-my"), "daily_sales_paid"))
    }

    @Test
    fun `bulk-select strings exist in both locales`() {
        val en = stringsFile("")
        val my = stringsFile("-my")
        for (name in listOf("select_keys", "delete_keys", "delete_selected_confirm", "selected_deleted", "keys_selected")) {
            assertTrue("'$name' missing in EN", stringNames(en).contains(name))
            assertTrue("'$name' missing in MY", stringNames(my).contains(name))
        }
        assertEquals("Delete %1\$d keys? This cannot be undone.", stringValue(en, "delete_selected_confirm"))
        assertEquals("Select", stringValue(en, "select_keys"))
        assertEquals("Delete keys", stringValue(en, "delete_keys"))
    }

    // ------------------------------------------------- today credit totals ---

    /** Epoch ms for a day/time in the test JVM's default timezone. */
    private fun at(day: Int, monthZeroBased: Int, year: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun creditKey(name: String, createdAt: Long?, price: Long?) =
        UnpaidCreditKey("sg", "k-$name", name, createdAt, 1_500_000_000_000L, null, price)

    @Test
    fun `summarizeTodayCredit counts only today-issued unpaid credit`() {
        // Dec 9 2026, 12:44 / 12:45 PM — the user's AungLin / AungThin case.
        val now = at(9, Calendar.DECEMBER, 2026, 15, 0)
        val keys = listOf(
            creditKey("AungLin", at(9, Calendar.DECEMBER, 2026, 12, 44), 10_000),
            creditKey("AungThin", at(9, Calendar.DECEMBER, 2026, 12, 45), 10_000),
            // Yesterday's unpaid credit: still unpaid, but not today's.
            creditKey("Yesterday", at(8, Calendar.DECEMBER, 2026, 18, 0), 7_000),
            // No creation time: day unknown, never counted.
            creditKey("Unknown", null, 4_000),
        )
        val totals = summarizeTodayCredit(keys, presets, now)
        assertEquals(2, totals.keys)
        assertEquals(20_000L, totals.totalKs)
        assertEquals("2 keys", totals.keysText())
        assertEquals("20,000 ks", totals.amountText())
    }

    @Test
    fun `summarizeTodayCredit is empty when nothing was issued today`() {
        val now = at(9, Calendar.DECEMBER, 2026, 15, 0)
        val keys = listOf(creditKey("Yesterday", at(8, Calendar.DECEMBER, 2026, 18, 0), 7_000))
        val totals = summarizeTodayCredit(keys, presets, now)
        assertEquals(0, totals.keys)
        assertEquals(0L, totals.totalKs)
    }

    // ------------------------------------------------- credit row names ---

    @Test
    fun `credit rows keep long names in full`() {
        // v1.0.12 item 3: "Aung..." truncation — the row data must carry
        // the whole name; the layout (Paid button on its own line) is
        // what stops the UI from cutting it.
        val keys = listOf(
            creditKey("AungLin", at(9, Calendar.DECEMBER, 2026, 12, 44), 10_000),
            creditKey("AungThin", at(9, Calendar.DECEMBER, 2026, 12, 45), 10_000),
            creditKey("AungVeryLongCustomerName", at(9, Calendar.DECEMBER, 2026, 12, 46), 10_000),
        )
        val rows = creditSaleRows(keys, presets)
        assertEquals(listOf("AungLin", "AungThin", "AungVeryLongCustomerName"), rows.map { it.name })
        assertEquals(listOf("3 M", "3 M", "3 M"), rows.map { it.termText })
        assertEquals(listOf(10_000L, 10_000L, 10_000L), rows.map { it.priceKs })
    }

    // ------------------------------------------------------ bulk select ---

    private fun row(keyId: String, name: String) = KeyRow(
        serverId = "sg",
        serverName = "SG",
        keyId = keyId,
        name = name,
        displayName = name,
        accessUrl = "ss://x",
        shareUrl = "ss://x",
        trafficBytes = 0L,
        dataLimitBytes = null,
        expiresAtEpochMs = null,
    )

    @Test
    fun `toggleSelection adds then removes the same key`() {
        val empty = emptySet<String>()
        val one = toggleSelection(empty, "k1")
        assertEquals(setOf("k1"), one)
        val two = toggleSelection(one, "k2")
        assertEquals(setOf("k1", "k2"), two)
        // Tapping a selected card again deselects it.
        assertEquals(setOf("k2"), toggleSelection(two, "k1"))
        assertEquals(emptySet<String>(), toggleSelection(setOf("k1"), "k1"))
    }

    @Test
    fun `keysToDelete returns exactly the selected keys in list order`() {
        val rows = listOf(row("k1", "SAW-SG"), row("k2", "BoZaw"), row("k3", "SawTin"), row("k4", "HlaYe"))
        // The sample case: SAW-SG + BoZaw selected, the rest untouched.
        assertEquals(
            listOf(rows[0], rows[1]),
            keysToDelete(setOf("k2", "k1"), rows),
        )
        // Nothing selected -> nothing deleted (the Cancel path).
        assertEquals(emptyList<KeyRow>(), keysToDelete(emptySet(), rows))
        // An unknown id selects nothing.
        assertEquals(emptyList<KeyRow>(), keysToDelete(setOf("nope"), rows))
    }

    @Test
    fun `dayStartMs groups the Dec 9 credit keys on one day`() {
        assertEquals(
            dayStartMs(at(9, Calendar.DECEMBER, 2026, 12, 44)),
            dayStartMs(at(9, Calendar.DECEMBER, 2026, 12, 45)),
        )
    }
}
