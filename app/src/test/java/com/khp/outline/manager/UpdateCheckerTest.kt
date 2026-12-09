package com.khp.outline.manager

import com.khp.outline.manager.data.UpdateChecker
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okio.Buffer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * In-app update network layer (v1.0.8): the public releases fetch and the
 * streaming APK download against a local MockWebServer. Never throws —
 * every failure path returns null.
 */
class UpdateCheckerTest {

    private lateinit var server: MockWebServer

    @After
    fun tearDown() {
        if (::server.isInitialized) server.shutdown()
    }

    private fun releaseJson(): String = """{
        "tag_name": "v1.0.8",
        "body": "Bug fixes\n\nversionCode: 9",
        "assets": [
            {"name": "khp-outline-manager-v1.0.8-release.apk",
             "browser_download_url": "https://example.com/khp-outline-manager-v1.0.8-release.apk"}
        ]
    }"""

    // ------------------------------------------------------- fetchLatest ---

    @Test
    fun `fetchLatest parses a 200 release`() = runBlocking {
        server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setResponseCode(200).setBody(releaseJson()))
        val checker = UpdateChecker(releasesUrl = server.url("/releases/latest").toString())
        val release = checker.fetchLatest()
        assertEquals("v1.0.8", release?.tag)
        assertEquals(9, release?.versionCode)
        assertTrue(release?.apkUrl?.endsWith(".apk") == true)
    }

    @Test
    fun `fetchLatest returns a release with null apkUrl when no apk asset`() = runBlocking {
        // v1.0.13: the network layer must NOT collapse "no asset" into
        // null (the generic failure) — the release comes back with a
        // null apkUrl so the UI can name the version plainly.
        server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{
            "tag_name": "v1.0.13",
            "body": "New stuff\n\nversionCode: 14",
            "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.com/notes.txt"}
            ]
        }"""))
        val checker = UpdateChecker(releasesUrl = server.url("/releases/latest").toString())
        val release = checker.fetchLatest()
        assertEquals("v1.0.13", release?.tag)
        assertEquals(14, release?.versionCode)
        assertNull(release?.apkUrl)
    }

    @Test
    fun `fetchLatest returns null on non-200`() = runBlocking {
        server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setResponseCode(404).setBody("Not Found"))
        val checker = UpdateChecker(releasesUrl = server.url("/releases/latest").toString())
        assertNull(checker.fetchLatest())
    }

    @Test
    fun `fetchLatest returns null on malformed body`() = runBlocking {
        server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setResponseCode(200).setBody("{not json"))
        val checker = UpdateChecker(releasesUrl = server.url("/releases/latest").toString())
        assertNull(checker.fetchLatest())
    }

    @Test
    fun `fetchLatest returns null when unreachable`() = runBlocking {
        server = MockWebServer().apply { start() }
        val url = server.url("/releases/latest").toString()
        server.shutdown()
        val checker = UpdateChecker(releasesUrl = url)
        assertNull(checker.fetchLatest())
    }

    // ------------------------------------------------------- downloadApk ---

    @Test
    fun `downloadApk writes the file and reports progress`() {
        runBlocking {
        server = MockWebServer().apply { start() }
        val bytes = ByteArray(10_000) { (it % 251).toByte() }
        server.enqueue(MockResponse().setResponseCode(200).setBody(Buffer().write(bytes)))
        val dir = Files.createTempDirectory("update-test").toFile()
        val seen = mutableListOf<Pair<Long, Long>>()
        val checker = UpdateChecker(releasesUrl = server.url("/").toString())
        val file = checker.downloadApk(server.url("/app.apk").toString(), dir, "v1.0.8") { downloaded, total ->
            seen += downloaded to total
        }
        assertTrue(file?.exists() == true)
        assertEquals(10_000L, file?.length())
        assertEquals("khp-outline-manager-v1.0.8.apk", file?.name)
        assertTrue(seen.isNotEmpty())
        assertEquals(10_000L, seen.last().first)
        assertEquals(10_000L, seen.last().second)
        dir.deleteRecursively()
        }
    }

    @Test
    fun `downloadApk replaces a stale partial file`() {
        runBlocking {
        server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setResponseCode(200).setBody("fresh-bytes"))
        val dir = Files.createTempDirectory("update-test").toFile()
        val stale = File(dir, "khp-outline-manager-v1.0.8.apk")
        stale.writeText("stale-partial-junk")
        val checker = UpdateChecker(releasesUrl = server.url("/").toString())
        val file = checker.downloadApk(server.url("/app.apk").toString(), dir, "v1.0.8") { _, _ -> }
        assertEquals("fresh-bytes", file?.readText())
        dir.deleteRecursively()
        }
    }

    @Test
    fun `downloadApk returns null on 404 and leaves no partial file`() {
        runBlocking {
        server = MockWebServer().apply { start() }
        server.enqueue(MockResponse().setResponseCode(404).setBody("Not Found"))
        val dir = Files.createTempDirectory("update-test").toFile()
        val stale = File(dir, "khp-outline-manager-v1.0.8.apk")
        stale.writeText("stale-partial-junk")
        val checker = UpdateChecker(releasesUrl = server.url("/").toString())
        assertNull(checker.downloadApk(server.url("/app.apk").toString(), dir, "v1.0.8") { _, _ -> })
        assertFalse(stale.exists())
        dir.deleteRecursively()
        }
    }
}
