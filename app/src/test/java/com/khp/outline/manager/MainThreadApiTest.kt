package com.khp.outline.manager

import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.api.TrustMode
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.security.KeyStore
import java.security.SecureRandom
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/**
 * Regression test (v1.0.2): the API client must never execute blocking
 * network I/O on its caller's thread.
 *
 * Root cause of the v1.0.0/v1.0.1 Add-server failure: MainViewModel.addServer
 * runs in viewModelScope (Dispatchers.Main) and OutlineApi performed the
 * blocking OkHttp execute() on that thread. On Android (targetSdk 36) that
 * throws NetworkOnMainThreadException — a RuntimeException, so
 * OutlineApi.classifyError mapped it to ApiError.Generic ("Something went
 * wrong") in EVERY trust mode, even though the server was up and Chrome
 * reached it. The v1.0.1 retest still failed with exactly that exception:
 * the v1.0.1 TLS fixes were aimed at the wrong layer. The fix moves the
 * blocking call to Dispatchers.IO inside OutlineApi.request().
 *
 * The test calls the client from a dedicated single-thread dispatcher
 * ("main-sim", standing in for Android's main thread) while the server
 * delays its response by 3s. A probe coroutine on the same single thread
 * must complete (after 500ms) WHILE the API call is still in flight —
 * which is only possible if the call hopped to another thread. Before the
 * fix the caller thread blocks inside execute() for the full 3s, so the
 * probe cannot run until the call returns and the "still in flight"
 * assertion fails.
 */
class MainThreadApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: OutlineApi

    @After
    fun tearDown() {
        if (::server.isInitialized) server.shutdown()
    }

    private fun delayedServerInfoBody(): MockResponse =
        MockResponse().setResponseCode(200)
            .setBody("""{"name":"Test Server","serverId":"test-id-1"}""")
            .setBodyDelay(3, TimeUnit.SECONDS)

    /** Runs [block] on a single thread named "main-sim" (the Android main thread). */
    private fun <T> onMainSim(block: suspend () -> T): T {
        val caller = Executors.newSingleThreadExecutor { r -> Thread(r, "main-sim") }
            .asCoroutineDispatcher()
        try {
            return runBlocking(caller) { block() }
        } finally {
            caller.close()
        }
    }

    /**
     * The probe must finish while the API call is still in flight.
     * Fails on the pre-fix code (caller thread blocked in execute()).
     */
    private suspend fun assertCallLeavesCallerThreadFree(
        call: suspend () -> Unit,
    ) {
        coroutineScope {
            val job = async { call() }
            val probe = async {
                delay(500)
                true
            }
            probe.await()
            assertFalse(
                "API call must still be in flight while the caller thread runs the probe",
                job.isCompleted,
            )
            job.await()
        }
    }

    @Test
    fun getServerDoesNotBlockCallerThread_plainHttp() {
        server = MockWebServer()
        server.enqueue(delayedServerInfoBody())
        server.start()
        api = OutlineApi()
        val base = server.url("/SECRET").toString().trimEnd('/')
        onMainSim {
            assertCallLeavesCallerThreadFree {
                val info = api.getServer(base, TrustMode.SystemTrust)
                assertEquals("Test Server", info.name)
            }
        }
    }

    @Test
    fun getServerDoesNotBlockCallerThread_realTlsTrustAll() {
        val ks = KeyStore.getInstance("PKCS12")
        javaClass.classLoader!!.getResourceAsStream("tls-test.p12").use { stream ->
            ks.load(stream, "test123".toCharArray())
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
        kmf.init(ks, "test123".toCharArray())
        val serverCtx = SSLContext.getInstance("TLS")
        serverCtx.init(kmf.keyManagers, null, SecureRandom())

        server = MockWebServer()
        server.useHttps(serverCtx.socketFactory, false)
        server.enqueue(delayedServerInfoBody())
        server.start()
        api = OutlineApi()
        val base = server.url("/SECRET").toString().trimEnd('/')
        // TrustAll is the mode the user actually used (bare URL + trust
        // toggle ON). The pin path is covered by TlsApiTest.
        onMainSim {
            assertCallLeavesCallerThreadFree {
                val info = api.getServer(base, TrustMode.TrustAll)
                assertEquals("Test Server", info.name)
            }
        }
    }
}
