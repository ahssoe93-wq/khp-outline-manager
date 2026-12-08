package com.khp.outline.manager

import com.khp.outline.manager.domain.PinLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.4 App Lock PIN: hashing + verification, pure functions. */
class PinLockTest {

    @Test
    fun validPinIsExactlyFourDigits() {
        assertTrue(PinLock.isValidPin("1234"))
        assertFalse(PinLock.isValidPin("123"))
        assertFalse(PinLock.isValidPin("12345"))
        assertFalse(PinLock.isValidPin("12a4"))
        assertFalse(PinLock.isValidPin(""))
    }

    @Test
    fun hashIsStableAndVerifies() {
        val hash = PinLock.hashPin("1234")
        assertEquals(hash, PinLock.hashPin("1234"))
        assertTrue(PinLock.verifyPin("1234", hash))
        assertFalse(PinLock.verifyPin("4321", hash))
    }

    @Test
    fun verifyRejectsBadInput() {
        assertFalse(PinLock.verifyPin("123", PinLock.hashPin("123")))
        assertFalse(PinLock.verifyPin("1234", ""))
        assertFalse(PinLock.verifyPin("1234", "not-a-hash"))
    }
}
