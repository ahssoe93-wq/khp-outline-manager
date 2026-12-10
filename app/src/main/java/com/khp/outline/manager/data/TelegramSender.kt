package com.khp.outline.manager.data

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * v1.0.7: send a backup file to Telegram via the Bot API `sendDocument`.
 *
 * Plain [HttpURLConnection] multipart/form-data — no new dependency (the
 * Outline API client uses OkHttp, but this sender must also work from the
 * WorkManager worker without pulling that stack in).
 *
 * SECURITY: the bot token and chat IDs are PASSED IN by the caller (they
 * live in the encrypted auto-backup settings, entered once by the user) —
 * nothing is stored or hardcoded here, and the token is NEVER logged.
 * Only the HTTP status / Telegram `ok` flag are logged on failure.
 *
 * Call off the main thread (the worker already runs on a background
 * dispatcher). Returns true only on HTTP 200 with `"ok": true`.
 */
object TelegramSender {

    private const val CONNECT_TIMEOUT_MS = 30_000
    private const val READ_TIMEOUT_MS = 60_000

    /** Outcome of a send, so the worker can tell a transient network error (retry) from a config error (don't retry). */
    sealed interface TelegramSendResult {
        data object Success : TelegramSendResult
        data class HttpError(val code: Int) : TelegramSendResult
        data object NetworkError : TelegramSendResult
        data object InvalidInput : TelegramSendResult
    }

    /**
     * Send [fileBytes] as a document named [fileName] with [caption] to
     * [chatId] using the bot identified by [botToken].
     * [baseUrl] is `https://api.telegram.org` in production; tests point it
     * at a local server.
     */
    fun sendDocument(
        botToken: String,
        chatId: String,
        fileBytes: ByteArray,
        fileName: String,
        caption: String,
        baseUrl: String = "https://api.telegram.org",
    ): Boolean = sendDocumentDetailed(botToken, chatId, fileBytes, fileName, caption, baseUrl) ==
        TelegramSendResult.Success

    fun sendDocumentDetailed(
        botToken: String,
        chatId: String,
        fileBytes: ByteArray,
        fileName: String,
        caption: String,
        baseUrl: String = "https://api.telegram.org",
    ): TelegramSendResult {
        if (botToken.isBlank() || chatId.isBlank() || fileBytes.isEmpty()) {
            return TelegramSendResult.InvalidInput
        }
        val boundary = "KHP-Backup-${System.currentTimeMillis()}"
        val body = buildMultipart(boundary, chatId, caption, fileName, fileBytes)
        val url = URL("${baseUrl.trimEnd('/')}/bot$botToken/sendDocument")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            setRequestProperty("Content-Length", body.size.toString())
        }
        return try {
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) return TelegramSendResult.HttpError(code)
            val text = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val ok = runCatching { JSONObject(text).optBoolean("ok", false) }.getOrDefault(false)
            if (ok) TelegramSendResult.Success else TelegramSendResult.HttpError(code)
        } catch (e: IOException) {
            TelegramSendResult.NetworkError
        } finally {
            conn.disconnect()
        }
    }

    /**
     * v1.0.18 (item 8): send a plain TEXT message ([text]) to [chatId]
     * via the Bot API `sendMessage` — the daily sales report. Same
     * plain-[HttpURLConnection] JSON POST as the document sender above,
     * no new dependency. Returns true only on HTTP 200 with `"ok": true`.
     */
    fun sendMessage(
        botToken: String,
        chatId: String,
        text: String,
        baseUrl: String = "https://api.telegram.org",
    ): TelegramSendResult {
        if (botToken.isBlank() || chatId.isBlank() || text.isBlank()) {
            return TelegramSendResult.InvalidInput
        }
        val body = JSONObject()
            .put("chat_id", chatId)
            .put("text", text)
            .toString()
            .toByteArray(Charsets.UTF_8)
        val url = URL("${baseUrl.trimEnd('/')}/bot$botToken/sendMessage")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "POST"
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Content-Length", body.size.toString())
        }
        return try {
            conn.outputStream.use { it.write(body) }
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) return TelegramSendResult.HttpError(code)
            val response = conn.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            val ok = runCatching { JSONObject(response).optBoolean("ok", false) }.getOrDefault(false)
            if (ok) TelegramSendResult.Success else TelegramSendResult.HttpError(code)
        } catch (e: IOException) {
            TelegramSendResult.NetworkError
        } finally {
            conn.disconnect()
        }
    }

    private fun buildMultipart(
        boundary: String,
        chatId: String,
        caption: String,
        fileName: String,
        fileBytes: ByteArray,
    ): ByteArray {
        val out = ByteArrayOutputStream()
        fun field(name: String, value: String) {
            out.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
            out.write("Content-Disposition: form-data; name=\"$name\"\r\n\r\n".toByteArray(Charsets.UTF_8))
            out.write(value.toByteArray(Charsets.UTF_8))
            out.write("\r\n".toByteArray(Charsets.UTF_8))
        }
        field("chat_id", chatId)
        if (caption.isNotEmpty()) field("caption", caption)
        out.write("--$boundary\r\n".toByteArray(Charsets.UTF_8))
        out.write(
            "Content-Disposition: form-data; name=\"document\"; filename=\"$fileName\"\r\n"
                .toByteArray(Charsets.UTF_8),
        )
        out.write("Content-Type: application/json\r\n\r\n".toByteArray(Charsets.UTF_8))
        out.write(fileBytes)
        out.write("\r\n".toByteArray(Charsets.UTF_8))
        out.write("--$boundary--\r\n".toByteArray(Charsets.UTF_8))
        return out.toByteArray()
    }
}
