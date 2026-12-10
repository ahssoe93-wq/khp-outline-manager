package com.khp.outline.manager.domain

import org.json.JSONException
import org.json.JSONObject

/**
 * In-app update (v1.0.8, user 2026-12-09).
 *
 * The app reads the PUBLIC GitHub releases API — no auth, no token:
 *   https://api.github.com/repos/ahssoe93-wq/khp-outline-manager/releases/latest
 * The coordinator creates the release with tag `v1.0.8`, a body line
 * `versionCode: 9`, and the release APK attached as an asset.
 *
 * Pure functions only, so the rules are unit-testable without a network.
 */
object AppUpdate {

    /** Release body line the coordinator writes, e.g. `versionCode: 9`. */
    val VERSION_CODE_REGEX = Regex("""versionCode\s*[:=]\s*(\d+)""")

    /**
     * v1.0.18 (item 4): the signing certificate every release APK is
     * built with — the restored debug keystore (see the keystore rule:
     * the workspace backup is restored before EVERY build, so the
     * certificate stays stable across versions). A new release installs
     * directly over the installed app ONLY when the installed
     * certificate matches this one; anything else means backup →
     * uninstall → install → restore. Lowercase hex, no colons.
     */
    const val EXPECTED_RELEASE_CERT_SHA256 =
        "aaddf896b2f49d79094e3bcaa49bebb30b867dc97daef4520bc7800fbb2993b6"

    /**
     * v1.0.18 (item 4): TRUE when the installed app was signed with a
     * DIFFERENT certificate than the releases — the update cannot
     * install over it, so the user must be warned BEFORE downloading.
     * A null installed cert (unreadable) never warns. Pure, unit-tested.
     */
    fun needsMigrationWarning(installedCertSha256: String?): Boolean =
        installedCertSha256 != null &&
            !installedCertSha256.equals(EXPECTED_RELEASE_CERT_SHA256, ignoreCase = true)

    /** v1.0.18 (item 4): TRUE when two certificate SHA-256 hex strings are the same cert. */
    fun sameCertificate(a: String?, b: String?): Boolean =
        a != null && b != null && a.equals(b, ignoreCase = true)

    /** The newest release on GitHub, as the app needs it. */
    data class ReleaseInfo(
        val tag: String,
        val body: String,
        /**
         * v1.0.13: null when the release has NO APK asset attached — the
         * release is still real (tag + versionCode are kept), so the UI
         * can say so plainly instead of failing with a generic error.
         */
        val apkUrl: String?,
        /** versionCode from the release body, or null when the body has none. */
        val versionCode: Int?,
    )

    /**
     * v1.0.13: the outcome of comparing one release against the
     * installed app — a distinct result for "newer, but no APK attached"
     * ([NoAsset], carrying the release so the UI can name the version),
     * never folded into the generic failure path.
     */
    sealed interface UpdateDecision {
        /** A newer release with a downloadable APK. */
        data class Available(val release: ReleaseInfo) : UpdateDecision
        /** A newer release whose APK asset is not attached yet. */
        data class NoAsset(val release: ReleaseInfo) : UpdateDecision
        /** Same or older — no update. */
        data object UpToDate : UpdateDecision
    }

    /**
     * v1.0.13: decide one release — [Available] when it is newer AND has
     * an APK, [NoAsset] when it is newer but has none, [UpToDate]
     * otherwise. The versionCode-in-body rule of [isUpdateAvailable]
     * still decides "newer" (body versionCode wins over tag semver).
     */
    fun decideUpdate(
        installedVersionCode: Int,
        installedVersionName: String,
        release: ReleaseInfo,
    ): UpdateDecision {
        if (!isUpdateAvailable(installedVersionCode, installedVersionName, release)) {
            return UpdateDecision.UpToDate
        }
        return if (release.apkUrl == null) {
            UpdateDecision.NoAsset(release)
        } else {
            UpdateDecision.Available(release)
        }
    }

    /**
     * Parse the `releases/latest` JSON. Returns null on malformed JSON,
     * a missing/blank tag_name, or a missing `assets` array. When several
     * assets end in `.apk`, the one whose name contains the release
     * version wins; otherwise the first `.apk` asset. v1.0.13: a release
     * with NO `.apk` asset still parses — [ReleaseInfo.apkUrl] is null —
     * so the caller can report "ready, but no download file yet"
     * instead of a generic failure.
     */
    fun parseLatestRelease(json: String): ReleaseInfo? {
        val root = try {
            JSONObject(json)
        } catch (e: JSONException) {
            return null
        }
        val tag = root.optString("tag_name").trim()
        if (tag.isEmpty()) return null
        val assets = root.optJSONArray("assets") ?: return null
        val version = tag.trimStart('v', 'V')
        var firstApkUrl: String? = null
        var versionedApkUrl: String? = null
        for (i in 0 until assets.length()) {
            val asset = assets.optJSONObject(i) ?: continue
            val name = asset.optString("name").trim()
            if (!name.endsWith(".apk", ignoreCase = true)) continue
            val url = asset.optString("browser_download_url").trim()
            if (url.isEmpty()) continue
            if (firstApkUrl == null) firstApkUrl = url
            if (version.isNotEmpty() && name.contains(version)) {
                versionedApkUrl = url
                break
            }
        }
        val apkUrl = versionedApkUrl ?: firstApkUrl
        val body = root.optString("body", "")
        return ReleaseInfo(tag, body, apkUrl, extractVersionCode(body))
    }

    /** `versionCode: 9` / `versionCode=9` in the release body; null when absent. */
    fun extractVersionCode(body: String): Int? =
        VERSION_CODE_REGEX.find(body)?.groupValues?.getOrNull(1)?.toIntOrNull()

    /**
     * TRUE when the release is newer than the installed app — and only
     * then. The release's versionCode (from the body) wins when present:
     * newer = release versionCode > installed versionCode. Without a
     * versionCode in the body, fall back to comparing the tag's semver
     * (leading 'v' stripped) against the installed versionName. Never
     * prompt for the same or an older version; a malformed tag (or a
     * malformed installed versionName in the fallback) is never an update.
     */
    fun isUpdateAvailable(
        installedVersionCode: Int,
        installedVersionName: String,
        release: ReleaseInfo,
    ): Boolean {
        val releaseCode = release.versionCode
        if (releaseCode != null) return releaseCode > installedVersionCode
        val releaseSemver = parseSemver(release.tag) ?: return false
        val installedSemver = parseSemver(installedVersionName) ?: return false
        return compareSemver(releaseSemver, installedSemver) > 0
    }

    /**
     * Release notes for the update dialog: the versionCode line is not
     * user-facing, so it is dropped; the rest is capped at ~500 chars.
     */
    fun notesPreview(body: String, maxChars: Int = 500): String {
        val cleaned = body.lines()
            .filterNot { VERSION_CODE_REGEX.containsMatchIn(it) }
            .joinToString("\n")
            .trim()
        return cleaned.take(maxChars)
    }

    /** "v1.0.8" / "1.0.8" -> [1, 0, 8]; null when any part is not a plain number. */
    internal fun parseSemver(version: String): List<Int>? {
        val stripped = version.trim().trimStart('v', 'V')
        if (stripped.isEmpty()) return null
        val parts = stripped.split('.')
        if (parts.isEmpty()) return null
        val numbers = mutableListOf<Int>()
        for (part in parts) {
            if (part.isEmpty() || !part.all { it.isDigit() }) return null
            numbers += part.toIntOrNull() ?: return null
        }
        return numbers
    }

    /** Component-wise compare, missing parts count as 0 ("1.0" == "1.0.0"). */
    internal fun compareSemver(a: List<Int>, b: List<Int>): Int {
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val av = a.getOrElse(i) { 0 }
            val bv = b.getOrElse(i) { 0 }
            if (av != bv) return av.compareTo(bv)
        }
        return 0
    }
}
