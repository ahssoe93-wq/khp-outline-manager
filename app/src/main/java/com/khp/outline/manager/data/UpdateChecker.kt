package com.khp.outline.manager.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.khp.outline.manager.domain.AppUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/**
 * In-app update network layer (v1.0.8).
 *
 * Reads the PUBLIC GitHub releases API — no auth, no token, never a
 * hardcoded secret — with a fresh OkHttp client on default system trust
 * (github.com is a public CA-signed host). Every method returns null on
 * ANY failure (offline, non-200, parse error) and never throws to the
 * caller.
 */
class UpdateChecker(
    private val releasesUrl: String = LATEST_RELEASE_URL,
    private val client: OkHttpClient = defaultClient(),
) {

    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/ahssoe93-wq/khp-outline-manager/releases/latest"

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    /**
     * The newest release on GitHub, or null on any failure (offline,
     * non-200, malformed JSON, missing tag). v1.0.13: a release whose
     * assets hold NO APK still returns a [AppUpdate.ReleaseInfo] — with
     * [AppUpdate.ReleaseInfo.apkUrl] null — so the caller can tell
     * "newer, but no download file yet" apart from a failed check.
     */
    suspend fun fetchLatest(): AppUpdate.ReleaseInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(releasesUrl)
                .header("Accept", "application/vnd.github+json")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body?.string() ?: return@withContext null
                AppUpdate.parseLatestRelease(body)
            }
        } catch (e: Exception) {
            null
        }
    }

    /**
     * Stream-download the APK asset to `destDir/khp-outline-manager-<tag>.apk`.
     * A stale/partial file of the same name is deleted before starting, and
     * a failed download leaves no partial file behind. [onProgress] gets
     * (bytes downloaded, total bytes, -1 when the server hides the total);
     * it runs on the IO thread — the caller posts it to UI state itself.
     * Returns the file only when it exists and is non-empty, else null.
     */
    suspend fun downloadApk(
        url: String,
        destDir: File,
        tag: String,
        onProgress: (downloaded: Long, total: Long) -> Unit,
    ): File? = withContext(Dispatchers.IO) {
        var dest: File? = null
        try {
            destDir.mkdirs()
            dest = File(destDir, "khp-outline-manager-$tag.apk")
            if (dest.exists()) dest.delete()
            val request = Request.Builder().url(url).build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val body = response.body ?: return@withContext null
                val total = body.contentLength()
                var downloaded = 0L
                body.byteStream().use { input ->
                    FileOutputStream(dest).use { out ->
                        val buf = ByteArray(8192)
                        while (true) {
                            val read = input.read(buf)
                            if (read == -1) break
                            out.write(buf, 0, read)
                            downloaded += read
                            onProgress(downloaded, total)
                        }
                    }
                }
            }
            if (dest.exists() && dest.length() > 0) dest else null
        } catch (e: Exception) {
            dest?.delete()
            null
        }
    }
}

/**
 * The system install prompt for a downloaded APK, via the app's
 * FileProvider (`${applicationId}.fileprovider`, cache-path `update/`).
 * The OS 'Allow from this source' grant happens once, handled by the
 * system — the app never installs anything itself.
 */
fun buildInstallIntent(context: Context, apkFile: File): Intent {
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile,
    )
    return Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, "application/vnd.android.package-archive")
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
