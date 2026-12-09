package com.khp.outline.manager

import com.khp.outline.manager.domain.AppUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.13 in-app update: the no-asset decision, the banner visibility
 * rule, and the every-launch check (no throttle).
 *
 * The throttle lived in MainViewModel.checkForUpdate (a once-a-day gate
 * on a SharedPreferences last-check timestamp); v1.0.13 deletes the gate
 * AND the timestamp storage, so there is no gate left to test — the
 * decision itself is stateless and a second check re-decides the same
 * release (see `decideUpdate is stateless`). A true second-launch test
 * of the ViewModel needs Robolectric/a device; the JVM suite has
 * neither, so the no-throttle guarantee is structural: no remaining
 * reference to getLastUpdateCheck/setLastUpdateCheck anywhere.
 */
class V1013UpdateTest {

    private fun release(
        tag: String = "v1.0.13",
        versionCode: Int? = 14,
        apkUrl: String? = "https://example.com/app.apk",
    ) = AppUpdate.ReleaseInfo(tag, "", apkUrl, versionCode)

    // ------------------------------------------------------- decideUpdate ---

    @Test
    fun `newer versionCode with apk is Available`() {
        val decision = AppUpdate.decideUpdate(13, "1.0.12", release())
        assertTrue(decision is AppUpdate.UpdateDecision.Available)
        assertEquals("v1.0.13", (decision as AppUpdate.UpdateDecision.Available).release.tag)
    }

    @Test
    fun `newer versionCode without apk is NoAsset, not a failure`() {
        // The plain message needs the version: the NoAsset result
        // carries the whole release (tag + versionCode).
        val decision = AppUpdate.decideUpdate(13, "1.0.12", release(apkUrl = null))
        assertTrue(decision is AppUpdate.UpdateDecision.NoAsset)
        val noAsset = decision as AppUpdate.UpdateDecision.NoAsset
        assertEquals("v1.0.13", noAsset.release.tag)
        assertEquals(14, noAsset.release.versionCode)
    }

    @Test
    fun `same or older versionCode is UpToDate even without apk`() {
        assertEquals(
            AppUpdate.UpdateDecision.UpToDate,
            AppUpdate.decideUpdate(14, "1.0.13", release(apkUrl = null)),
        )
        assertEquals(
            AppUpdate.UpdateDecision.UpToDate,
            AppUpdate.decideUpdate(15, "1.0.14", release(apkUrl = null)),
        )
    }

    @Test
    fun `semver fallback newer tag without apk is NoAsset`() {
        val decision = AppUpdate.decideUpdate(
            13, "1.0.12", release(tag = "v1.0.13", versionCode = null, apkUrl = null),
        )
        assertTrue(decision is AppUpdate.UpdateDecision.NoAsset)
    }

    @Test
    fun `semver fallback same tag is UpToDate`() {
        assertEquals(
            AppUpdate.UpdateDecision.UpToDate,
            AppUpdate.decideUpdate(
                13, "1.0.13",
                release(tag = "v1.0.13", versionCode = null, apkUrl = null),
            ),
        )
    }

    @Test
    fun `decideUpdate is stateless - a second check re-decides the same release`() {
        // v1.0.13: no once-a-day gate, no "already checked" memory — the
        // second launch sees the same newer release again.
        val first = AppUpdate.decideUpdate(13, "1.0.12", release())
        val second = AppUpdate.decideUpdate(13, "1.0.12", release())
        assertEquals(first, second)
        assertTrue(second is AppUpdate.UpdateDecision.Available)
        val firstNoAsset = AppUpdate.decideUpdate(13, "1.0.12", release(apkUrl = null))
        val secondNoAsset = AppUpdate.decideUpdate(13, "1.0.12", release(apkUrl = null))
        assertEquals(firstNoAsset, secondNoAsset)
        assertTrue(secondNoAsset is AppUpdate.UpdateDecision.NoAsset)
    }

    // ------------------------------------------------- banner visibility ---

    @Test
    fun `banner shows when an update is known and not dismissed`() {
        assertTrue(isUpdateBannerVisible(release(), dismissed = false))
    }

    @Test
    fun `banner hides after dismiss`() {
        assertFalse(isUpdateBannerVisible(release(), dismissed = true))
    }

    @Test
    fun `banner hides when no update is known`() {
        assertFalse(isUpdateBannerVisible(null, dismissed = false))
        assertFalse(isUpdateBannerVisible(null, dismissed = true))
    }
}
