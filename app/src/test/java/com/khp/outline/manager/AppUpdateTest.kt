package com.khp.outline.manager

import com.khp.outline.manager.domain.AppUpdate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * In-app update rules (v1.0.8): release parsing, versionCode extraction,
 * and the newer/same/older decision — including the semver fallback when
 * the release body carries no versionCode.
 */
class AppUpdateTest {

    private fun releaseJson(
        tag: String = "v1.0.8",
        body: String = "Bug fixes\n\nversionCode: 9",
        assets: String = """[{"name": "khp-outline-manager-v1.0.8-release.apk", "browser_download_url": "https://github.com/ahssoe93-wq/khp-outline-manager/releases/download/v1.0.8/khp-outline-manager-v1.0.8-release.apk"}]""",
    ): String {
        // JSON string values may not hold literal newlines — escape them.
        val escapedBody = body.replace("\\", "\\\\").replace("\n", "\\n")
        return """{"tag_name": "$tag", "body": "$escapedBody", "assets": $assets}"""
    }

    // ------------------------------------------------------- parseLatestRelease ---

    @Test
    fun `parse valid release picks apk and versionCode`() {
        val release = AppUpdate.parseLatestRelease(releaseJson())
        assertEquals("v1.0.8", release?.tag)
        assertEquals(9, release?.versionCode)
        assertTrue(release?.apkUrl?.endsWith(".apk") == true)
        assertTrue(release?.apkUrl?.contains("v1.0.8") == true)
    }

    @Test
    fun `parse prefers the apk whose name contains the version`() {
        val json = releaseJson(
            assets = """[
                {"name": "other-v1.0.7-release.apk", "browser_download_url": "https://example.com/old.apk"},
                {"name": "khp-outline-manager-v1.0.8-release.apk", "browser_download_url": "https://example.com/new.apk"}
            ]""",
        )
        val release = AppUpdate.parseLatestRelease(json)
        assertEquals("https://example.com/new.apk", release?.apkUrl)
    }

    @Test
    fun `parse falls back to first apk when none matches the version`() {
        val json = releaseJson(
            assets = """[
                {"name": "app-release.apk", "browser_download_url": "https://example.com/app.apk"},
                {"name": "app-debug.apk", "browser_download_url": "https://example.com/debug.apk"}
            ]""",
        )
        val release = AppUpdate.parseLatestRelease(json)
        assertEquals("https://example.com/app.apk", release?.apkUrl)
    }

    @Test
    fun `parse ignores non-apk assets`() {
        val json = releaseJson(
            assets = """[
                {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"},
                {"name": "khp-outline-manager-v1.0.8-release.apk", "browser_download_url": "https://example.com/new.apk"}
            ]""",
        )
        val release = AppUpdate.parseLatestRelease(json)
        assertEquals("https://example.com/new.apk", release?.apkUrl)
    }

    @Test
    fun `parse keeps the release with null apkUrl when no apk asset`() {
        // v1.0.13: a release with no APK is NOT a parse failure — the tag
        // and versionCode are kept so the UI can say the download file
        // is not attached yet, instead of a generic failure.
        val json = releaseJson(assets = """[{"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"}]""")
        val release = AppUpdate.parseLatestRelease(json)
        assertEquals("v1.0.8", release?.tag)
        assertEquals(9, release?.versionCode)
        assertNull(release?.apkUrl)
    }

    @Test
    fun `parse keeps the release with null apkUrl when assets are empty`() {
        val release = AppUpdate.parseLatestRelease(releaseJson(assets = "[]"))
        assertEquals("v1.0.8", release?.tag)
        assertNull(release?.apkUrl)
    }

    @Test
    fun `parse returns null when assets missing`() {
        assertNull(AppUpdate.parseLatestRelease("""{"tag_name": "v1.0.8", "body": "x"}"""))
    }

    @Test
    fun `parse returns null when tag missing`() {
        assertNull(AppUpdate.parseLatestRelease("""{"body": "x", "assets": []}"""))
    }

    @Test
    fun `parse returns null on malformed json`() {
        assertNull(AppUpdate.parseLatestRelease("{not json"))
        assertNull(AppUpdate.parseLatestRelease(""))
    }

    @Test
    fun `parse keeps null versionCode when body has none`() {
        val release = AppUpdate.parseLatestRelease(releaseJson(body = "Just bug fixes"))
        assertEquals("v1.0.8", release?.tag)
        assertNull(release?.versionCode)
    }

    // ------------------------------------------------------- extractVersionCode ---

    @Test
    fun `extractVersionCode reads colon and equals forms`() {
        assertEquals(9, AppUpdate.extractVersionCode("versionCode: 9"))
        assertEquals(9, AppUpdate.extractVersionCode("versionCode=9"))
        assertEquals(12, AppUpdate.extractVersionCode("notes\nversionCode:  12\nmore"))
    }

    @Test
    fun `extractVersionCode returns null when absent`() {
        assertNull(AppUpdate.extractVersionCode("Bug fixes only"))
        assertNull(AppUpdate.extractVersionCode(""))
        assertNull(AppUpdate.extractVersionCode("versionCode: nine"))
    }

    // ------------------------------------------------------- isUpdateAvailable ---

    private fun release(tag: String = "v1.0.8", versionCode: Int? = 9) =
        AppUpdate.ReleaseInfo(tag, "", "https://example.com/app.apk", versionCode)

    @Test
    fun `newer versionCode is an update`() {
        assertTrue(AppUpdate.isUpdateAvailable(8, "1.0.7", release()))
    }

    @Test
    fun `same versionCode is not an update`() {
        assertFalse(AppUpdate.isUpdateAvailable(9, "1.0.8", release()))
    }

    @Test
    fun `older versionCode is not an update`() {
        assertFalse(AppUpdate.isUpdateAvailable(10, "1.0.9", release()))
    }

    @Test
    fun `versionCode wins over the tag`() {
        // Tag says 1.0.8 but the body says code 8 == installed: not an update.
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.7", release(versionCode = 8)))
    }

    @Test
    fun `fallback semver newer tag is an update`() {
        assertTrue(AppUpdate.isUpdateAvailable(8, "1.0.7", release(versionCode = null)))
        assertTrue(AppUpdate.isUpdateAvailable(8, "1.0.7", release(tag = "1.0.8", versionCode = null)))
    }

    @Test
    fun `fallback semver same or older tag is not an update`() {
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.8", release(versionCode = null)))
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.9", release(versionCode = null)))
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.7", release(tag = "v1.0.7", versionCode = null)))
    }

    @Test
    fun `fallback malformed tag never prompts`() {
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.7", release(tag = "latest", versionCode = null)))
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.7", release(tag = "v1.0.x", versionCode = null)))
        assertFalse(AppUpdate.isUpdateAvailable(8, "1.0.7", release(tag = "", versionCode = null)))
    }

    @Test
    fun `fallback malformed installed version never prompts`() {
        assertFalse(AppUpdate.isUpdateAvailable(8, "", release(versionCode = null)))
        assertFalse(AppUpdate.isUpdateAvailable(8, "beta", release(versionCode = null)))
    }

    // ------------------------------------------------------- notesPreview ---

    @Test
    fun `notesPreview drops the versionCode line and caps length`() {
        val notes = AppUpdate.notesPreview("Fixes\n\nversionCode: 9\nMore fixes")
        assertEquals("Fixes\n\nMore fixes", notes)
        val long = AppUpdate.notesPreview("x".repeat(600))
        assertEquals(500, long.length)
    }
}
