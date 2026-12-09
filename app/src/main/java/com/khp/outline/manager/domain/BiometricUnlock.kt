package com.khp.outline.manager.domain

/**
 * v1.0.16 (Phase 2, item 3): fingerprint unlock for the App Lock.
 *
 * Fingerprint only UNLOCKS — it never replaces or reveals the PIN:
 * the PIN hash stays the only stored credential (see [PinLock] /
 * SecureStore), turning fingerprint off returns to PIN-only, and a
 * device with no enrolled biometrics (or API < 28) is PIN-only too.
 * The BiometricPrompt UI itself lives in MainActivity (framework
 * android.hardware.biometrics.BiometricPrompt, API 28+, no new
 * dependency); what is pinned here is the JVM-testable decision:
 * given the setting, whether a PIN is set, the device's biometric
 * state and the SDK level, which unlock path the lock screen offers.
 */

/** What the device reports about biometrics (mapped from BiometricManager in MainActivity). */
enum class BiometricState {
    /** At least one biometric enrolled and usable. */
    AVAILABLE,
    /** Hardware exists but nothing is enrolled. */
    NONE_ENROLLED,
    /** No biometric hardware at all. */
    NO_HARDWARE,
    /** Anything else (hardware unavailable, lockout, unknown). */
    UNAVAILABLE,
}

/** Which unlock path the lock screen offers first. */
enum class LockMethod {
    /** Offer fingerprint first; PIN is always the fallback. */
    FINGERPRINT_FIRST,
    /** PIN only. */
    PIN_ONLY,
}

/**
 * Fingerprint first only when ALL of these hold: the user turned it
 * on, a PIN is set (fingerprint never stands alone — there must
 * always be a PIN to fall back to), the device runs API 28+ (the
 * framework BiometricPrompt floor) and biometrics are available.
 * Every other combination is PIN-only.
 */
fun decideLockMethod(
    fingerprintEnabled: Boolean,
    pinSet: Boolean,
    state: BiometricState,
    sdkInt: Int,
): LockMethod =
    if (fingerprintEnabled && pinSet && sdkInt >= 28 && state == BiometricState.AVAILABLE) {
        LockMethod.FINGERPRINT_FIRST
    } else {
        LockMethod.PIN_ONLY
    }

/** Whether the "Use fingerprint" switch can be offered at all on this device. */
fun fingerprintCanBeOffered(state: BiometricState, sdkInt: Int): Boolean =
    sdkInt >= 28 && state == BiometricState.AVAILABLE
