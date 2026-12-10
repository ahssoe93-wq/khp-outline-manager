package com.khp.outline.manager.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLException

/**
 * Outline Server Management API client (Shadowbox API), implemented from the
 * API brief: endpoints verified against the official Outline docs and the
 * reference app's behaviour. Only the confirmed endpoints are used:
 *
 *   GET    /server
 *   GET    /access-keys
 *   POST   /access-keys
 *   PUT    /access-keys/{id}/name
 *   PUT    /access-keys/{id}/data-limit
 *   DELETE /access-keys/{id}/data-limit
 *   DELETE /access-keys/{id}
 *   GET    /metrics/transfer
 *
 * Auth is the Management API URL itself (the secret path segment is the
 * credential) — no Authorization header, no login call. A wrong secret
 * surfaces as HTTP 404. The API URL is never logged.
 *
 * Unverified endpoints (metrics on/off, /server/info, hostname changes) are
 * deliberately NOT implemented in v1.
 */
class OutlineApi {

    private val clients = mutableMapOf<TrustMode, OkHttpClient>()

    private fun clientFor(mode: TrustMode): OkHttpClient = synchronized(clients) {
        clients.getOrPut(mode) {
            val builder = OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .writeTimeout(15, TimeUnit.SECONDS)
            when (mode) {
                TrustMode.SystemTrust -> Unit // default system trust
                TrustMode.TrustAll, is TrustMode.PinSha256 -> {
                    val (context, trustManager) = CertTrust.sslContextFor(mode)
                    builder.sslSocketFactory(context.socketFactory, trustManager)
                    // The cert is self-signed for an IP/hostname the system
                    // cannot verify; trust is decided by the mode above.
                    builder.hostnameVerifier { _, _ -> true }
                }
            }
            builder.build()
        }
    }

    private fun base(apiUrl: String): String = apiUrl.trim().trimEnd('/')

    /**
     * v1.0.2 — the blocking OkHttp execute() MUST run on Dispatchers.IO.
     * v1.0.0/v1.0.1 executed it on the caller's thread: from the ViewModel
     * that is Dispatchers.Main, where Android throws
     * NetworkOnMainThreadException (a RuntimeException, so classifyError
     * mapped it to ApiError.Generic) in EVERY trust mode, even though the
     * server was up and Chrome reached it. The v1.0.1 retest still failed
     * with exactly that exception — the TLS fixes were aimed at the wrong
     * layer. All public API methods are therefore suspend functions; call
     * them from a coroutine (the repository already does).
     */
    @Throws(IOException::class)
    private suspend fun request(
        apiUrl: String,
        mode: TrustMode,
        method: String,
        path: String,
        jsonBody: JSONObject? = null,
    ): String? {
        val url = base(apiUrl) + path
        val body = jsonBody?.toString()?.toRequestBody("application/json".toMediaType())
        val reqBuilder = Request.Builder().url(url)
        when (method) {
            "GET" -> reqBuilder.get()
            "POST" -> reqBuilder.post(body ?: "".toRequestBody(null))
            "PUT" -> reqBuilder.put(body ?: "".toRequestBody(null))
            "DELETE" -> if (body != null) reqBuilder.delete(body) else reqBuilder.delete()
            else -> throw IllegalArgumentException("Unsupported method $method")
        }
        return withContext(Dispatchers.IO) {
            clientFor(mode).newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful) {
                    if (resp.code == 404) throw WrongSecretException()
                    throw IOException("HTTP ${resp.code} for $method $path")
                }
                resp.body?.string()
            }
        }
    }

    /** GET /server — validates the URL and returns the server's display name. */
    @Throws(IOException::class)
    suspend fun getServer(apiUrl: String, mode: TrustMode): ServerInfo {
        val raw = request(apiUrl, mode, "GET", "/server")
            ?: throw IOException("Empty response from /server")
        val json = JSONObject(raw)
        return ServerInfo(
            name = json.optString("name", ""),
            serverId = json.optString("serverId", ""),
        )
    }

    /** GET /access-keys — list. Unknown fields are ignored (org.json is lenient). */
    @Throws(IOException::class)
    suspend fun getKeys(apiUrl: String, mode: TrustMode): List<RemoteKey> {
        val raw = request(apiUrl, mode, "GET", "/access-keys")
            ?: throw IOException("Empty response from /access-keys")
        val keys = mutableListOf<RemoteKey>()
        val arr: JSONArray = JSONObject(raw).optJSONArray("accessKeys") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val limitObj = o.optJSONObject("dataLimit")
            keys += RemoteKey(
                id = o.optString("id", ""),
                name = o.optString("name", ""),
                accessUrl = o.optString("accessUrl", ""),
                dataLimitBytes = if (!o.isNull("dataLimit")) limitObj?.optLong("bytes") else null,
                // Newer servers return the password in the list; older ones do
                // not — the password is always inside accessUrl as well.
                password = o.optString("password", "").ifEmpty { null },
            )
        }
        return keys
    }

    /** GET /metrics/transfer — bytes per key id. Failure must never fail a refresh. */
    suspend fun getTransfer(apiUrl: String, mode: TrustMode): Map<String, Long> {
        return try {
            val raw = request(apiUrl, mode, "GET", "/metrics/transfer") ?: return emptyMap()
            val map = mutableMapOf<String, Long>()
            val obj = JSONObject(raw).optJSONObject("bytesTransferredByUserId") ?: return emptyMap()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val id = keys.next()
                map[id] = obj.optLong(id, 0L)
            }
            map
        } catch (e: Exception) {
            emptyMap() // metrics failure is swallowed by design (see brief §1.6)
        }
    }

    /**
     * POST /access-keys — creates a key, optionally with a name in the body.
     * v1.0.3: [password] recreates a key with the SAME password (the official
     * API accepts it — see brief §1.5). Used by full-key restore so old
     * customer links keep working after a server dies. Null = server picks one.
     */
    @Throws(IOException::class)
    suspend fun createKey(apiUrl: String, mode: TrustMode, name: String?, password: String? = null): RemoteKey {
        val body = JSONObject()
        if (!name.isNullOrBlank()) body.put("name", name)
        if (!password.isNullOrBlank()) body.put("password", password)
        val raw = request(apiUrl, mode, "POST", "/access-keys", if (body.length() == 0) null else body)
            ?: throw IOException("Empty response from POST /access-keys")
        val o = JSONObject(raw)
        val limitObj = o.optJSONObject("dataLimit")
        return RemoteKey(
            id = o.optString("id", ""),
            name = o.optString("name", ""),
            accessUrl = o.optString("accessUrl", ""),
            dataLimitBytes = if (o.has("dataLimit")) limitObj?.optLong("bytes") else null,
            password = o.optString("password", "").ifEmpty { null },
        )
    }

    /** PUT /access-keys/{id}/name — 204 on success. */
    @Throws(IOException::class)
    suspend fun renameKey(apiUrl: String, mode: TrustMode, keyId: String, name: String) {
        request(apiUrl, mode, "PUT", "/access-keys/$keyId/name", JSONObject().put("name", name))
    }

    /** PUT /access-keys/{id}/data-limit — bytes. */
    @Throws(IOException::class)
    suspend fun setDataLimit(apiUrl: String, mode: TrustMode, keyId: String, bytes: Long) {
        val body = JSONObject().put("limit", JSONObject().put("bytes", bytes))
        request(apiUrl, mode, "PUT", "/access-keys/$keyId/data-limit", body)
    }

    /** DELETE /access-keys/{id}/data-limit. */
    @Throws(IOException::class)
    suspend fun removeDataLimit(apiUrl: String, mode: TrustMode, keyId: String) {
        request(apiUrl, mode, "DELETE", "/access-keys/$keyId/data-limit")
    }

    /** DELETE /access-keys/{id} — 204 on success. */
    @Throws(IOException::class)
    suspend fun deleteKey(apiUrl: String, mode: TrustMode, keyId: String) {
        request(apiUrl, mode, "DELETE", "/access-keys/$keyId")
    }

    /** Map a raw failure to the user-facing error kind (see brief §1.9). */
    fun classifyError(e: Exception): ApiError = when (e) {
        is WrongSecretException -> ApiError.WrongSecret
        is SSLException -> ApiError.Certificate
        is org.json.JSONException -> ApiError.ParseError
        is IOException -> ApiError.Unreachable
        else -> ApiError.Generic
    }
}

data class ServerInfo(val name: String, val serverId: String)

data class RemoteKey(
    val id: String,
    val name: String,
    val accessUrl: String,
    val dataLimitBytes: Long?,
    /** Shadowsocks password (may be absent on old servers — see accessUrl). */
    val password: String? = null,
)

/** The server answered 404 — in this API that means a wrong URL/secret. */
class WrongSecretException : IOException("Server answered 404 (wrong Management URL/secret)")

enum class ApiError {
    WrongSecret, Certificate, Unreachable, Generic, ParseError, Storage,
    /** v1.0.17 (item 5): the phone itself has no internet — checked before any server error. */
    NoInternet,
}
