package com.khp.outline.manager

import com.khp.outline.manager.data.TelegramSender
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** v1.0.7: Telegram sendDocument (multipart) against a MockWebServer. */
class TelegramSenderTest {

    private lateinit var server: MockWebServer
    private lateinit var baseUrl: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        baseUrl = server.url("/").toString().trimEnd('/')
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private val bytes = """{"version":2,"servers":[]}""".toByteArray(Charsets.UTF_8)

    @Test
    fun sendDocumentOkReturnsTrue() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":true,"result":{}}"""))
        assertTrue(TelegramSender.sendDocument("TOKEN123", "111", bytes, "outline_SG_2026-12-09_21-00.json", "💜SG_2026-12-09_21-00", baseUrl))
        val req = server.takeRequest()
        assertEquals("/botTOKEN123/sendDocument", req.path)
        assertTrue(req.getHeader("Content-Type")!!.startsWith("multipart/form-data; boundary="))
        val body = req.body.readUtf8()
        assertTrue(body.contains("name=\"chat_id\""))
        assertTrue(body.contains("111"))
        assertTrue(body.contains("name=\"caption\""))
        assertTrue(body.contains("💜SG_2026-12-09_21-00"))
        assertTrue(body.contains("filename=\"outline_SG_2026-12-09_21-00.json\""))
        assertTrue(body.contains("""{"version":2,"servers":[]}"""))
    }

    @Test
    fun sendDocumentHttpErrorReturnsFalse() {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"ok":false}"""))
        assertFalse(TelegramSender.sendDocument("BAD", "111", bytes, "f.json", "c", baseUrl))
    }

    @Test
    fun sendDocumentOkFalseReturnsFalse() {
        server.enqueue(MockResponse().setResponseCode(200).setBody("""{"ok":false,"description":"chat not found"}"""))
        assertFalse(TelegramSender.sendDocument("TOKEN123", "999", bytes, "f.json", "c", baseUrl))
    }

    @Test
    fun sendDocumentDetailedDistinguishesNetworkError() {
        // No server listening on this port -> connection refused -> NetworkError.
        val dead = "http://127.0.0.1:1"
        val result = TelegramSender.sendDocumentDetailed("TOKEN123", "111", bytes, "f.json", "c", dead)
        assertEquals(TelegramSender.TelegramSendResult.NetworkError, result)
    }

    @Test
    fun blankInputsReturnFalseWithoutRequest() {
        assertFalse(TelegramSender.sendDocument("", "111", bytes, "f.json", "c", baseUrl))
        assertFalse(TelegramSender.sendDocument("TOKEN123", "  ", bytes, "f.json", "c", baseUrl))
        assertFalse(TelegramSender.sendDocument("TOKEN123", "111", ByteArray(0), "f.json", "c", baseUrl))
        assertEquals(0, server.requestCount)
    }
}
