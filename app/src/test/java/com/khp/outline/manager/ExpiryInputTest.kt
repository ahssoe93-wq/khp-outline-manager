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
}
