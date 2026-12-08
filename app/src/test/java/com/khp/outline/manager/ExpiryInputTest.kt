package com.khp.outline.manager

import com.khp.outline.manager.domain.ExpiryInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** v1.0.3 custom expiry input: strict dd/mm/yyyy + HH:mm parsing. */
class ExpiryInputTest {

    @Test
    fun parsesValidDate() {
        val ms = ExpiryInput.parseDateDdMmYyyy("31/12/2026")
        assertEquals("31/12/2026", ExpiryInput.formatDateDdMmYyyy(ms!!))
    }

    @Test
    fun rejectsInvalidDates() {
        assertNull(ExpiryInput.parseDateDdMmYyyy("31/02/2026")) // no Feb 31
        assertNull(ExpiryInput.parseDateDdMmYyyy("2026-12-31")) // wrong order
        assertNull(ExpiryInput.parseDateDdMmYyyy("31/13/2026")) // month 13
        assertNull(ExpiryInput.parseDateDdMmYyyy("abc"))
        assertNull(ExpiryInput.parseDateDdMmYyyy(""))
    }

    @Test
    fun parsesValidTime() {
        assertEquals(23 to 59, ExpiryInput.parseTimeHhMm("23:59"))
        assertEquals(0 to 0, ExpiryInput.parseTimeHhMm("00:00"))
        assertNull(ExpiryInput.parseTimeHhMm("24:00"))
        assertNull(ExpiryInput.parseTimeHhMm("9:00"))
        assertNull(ExpiryInput.parseTimeHhMm("abc"))
    }

    @Test
    fun combineDateAndTime() {
        val dateMs = ExpiryInput.parseDateDdMmYyyy("31/12/2026")!!
        val combined = ExpiryInput.combine(dateMs, 23, 59)
        assertEquals("31/12/2026", ExpiryInput.formatDateDdMmYyyy(combined))
        assertEquals("23:59", ExpiryInput.formatTimeHhMm(combined))
    }

    @Test
    fun currentTimeIsValidHhMm() {
        val text = ExpiryInput.currentTimeHhMm()
        val parsed = ExpiryInput.parseTimeHhMm(text)
        assertEquals(text, "%02d:%02d".format(parsed!!.first, parsed.second))
    }

    // ---------- v1.0.7: night-12 expiry ----------

    @Test
    fun night12IsNextDayMidnight() {
        // 9 Jan 2027 night 12:00 = 10 Jan 2027 00:00 (key works the full 9th).
        val date = ExpiryInput.parseDateDdMmYyyy("09/01/2027")!!
        val night = ExpiryInput.night12(date)
        assertEquals("10/01/2027", ExpiryInput.formatDateDdMmYyyy(night))
        assertEquals("00:00", ExpiryInput.formatTimeHhMm(night))
    }

    @Test
    fun night12CrossesYearBoundary() {
        val date = ExpiryInput.parseDateDdMmYyyy("31/12/2026")!!
        val night = ExpiryInput.night12(date)
        assertEquals("01/01/2027", ExpiryInput.formatDateDdMmYyyy(night))
        assertEquals("00:00", ExpiryInput.formatTimeHhMm(night))
    }

    @Test
    fun presetExpiryIsNight12OfExpiryDate() {
        // 1M key issued 9 Dec 2026 -> night 12:00 of 9 Jan 2027.
        val now = ExpiryInput.parseDateDdMmYyyy("09/12/2026")!!
        val expiry = ExpiryInput.presetExpiryEpochMs(1, now)
        assertEquals("10/01/2027", ExpiryInput.formatDateDdMmYyyy(expiry))
        assertEquals("00:00", ExpiryInput.formatTimeHhMm(expiry))
    }

    @Test
    fun renewalExtendsFromOldExpiry() {
        // Old expiry night 12:00 of 9 Jan 2027, renewed 1M early (20 Dec)
        // -> night 12:00 of 9 Feb 2027: the remaining days are kept.
        val oldExpiry = ExpiryInput.night12(ExpiryInput.parseDateDdMmYyyy("09/01/2027")!!)
        val now = ExpiryInput.parseDateDdMmYyyy("20/12/2026")!!
        val renewed = ExpiryInput.renewalExpiryEpochMs(oldExpiry, 1, null, now)
        assertEquals("10/02/2027", ExpiryInput.formatDateDdMmYyyy(renewed))
        assertEquals("00:00", ExpiryInput.formatTimeHhMm(renewed))
    }

    @Test
    fun renewalFromTodayWhenOldExpiryPassed() {
        // Old expiry (10 Nov 2026) already passed on 9 Dec -> start from
        // today: 1M from 9 Dec = night 12:00 of 9 Jan 2027.
        val oldExpiry = ExpiryInput.night12(ExpiryInput.parseDateDdMmYyyy("09/11/2026")!!)
        val now = ExpiryInput.parseDateDdMmYyyy("09/12/2026")!!
        val renewed = ExpiryInput.renewalExpiryEpochMs(oldExpiry, 1, null, now)
        assertEquals("10/01/2027", ExpiryInput.formatDateDdMmYyyy(renewed))
    }

    @Test
    fun renewalWithNoOldExpiryStartsToday() {
        val now = ExpiryInput.parseDateDdMmYyyy("09/12/2026")!!
        val renewed = ExpiryInput.renewalExpiryEpochMs(null, 2, null, now)
        assertEquals("10/02/2027", ExpiryInput.formatDateDdMmYyyy(renewed))
    }

    @Test
    fun renewalByDays() {
        val oldExpiry = ExpiryInput.night12(ExpiryInput.parseDateDdMmYyyy("09/01/2027")!!)
        val now = ExpiryInput.parseDateDdMmYyyy("20/12/2026")!!
        val renewed = ExpiryInput.renewalExpiryEpochMs(oldExpiry, null, 30, now)
        assertEquals("09/02/2027", ExpiryInput.formatDateDdMmYyyy(renewed))
    }
}
