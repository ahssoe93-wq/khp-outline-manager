package com.khp.outline.manager

import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.api.TrustMode
import com.khp.outline.manager.api.WrongSecretException
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * API client tests against a MockWebServer standing in for an Outline server
 * (plain HTTP here — the trust mode only matters for the self-signed HTTPS
 * case, which is exercised by the Python mock + curl check instead).
 */
class OutlineApiTest {

    private lateinit var server: MockWebServer
    private lateinit var api: OutlineApi
    private lateinit var base: String

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
        api = OutlineApi()
        base = server.url("/SECRET").toString().trimEnd('/')
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun getServerReadsName() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"name":"My Server","serverId":"abc-123","metricsEnabled":true}"""),
        )
        val info = runBlocking { api.getServer(base, TrustMode.SystemTrust) }
        assertEquals("My Server", info.name)
        assertEquals("abc-123", info.serverId)
        assertEquals("/SECRET/server", server.takeRequest().path)
    }

    @Test
    fun getKeysParsesListAndLimits() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"accessKeys":[
                    {"id":"0","name":"Key 1","accessUrl":"ss://abc@1.2.3.4:443/?outline=1#Key%201","dataLimit":{"bytes":400000000000}},
                    {"id":"1","name":"","accessUrl":"ss://def@1.2.3.4:443/?outline=1"},
                    {"id":"2","name":"Alice","accessUrl":"ss://ghi@1.2.3.4:443/?outline=1#Alice","port":443,"method":"chacha20-ietf-poly1305","password":"secret","extraUnknownField":true}
                ]}""",
            ),
        )
        val keys = runBlocking { api.getKeys(base, TrustMode.SystemTrust) }
        assertEquals(3, keys.size)
        assertEquals("0", keys[0].id)
        assertEquals(400_000_000_000L, keys[0].dataLimitBytes)
        assertEquals("", keys[1].name)
        assertNull(keys[1].dataLimitBytes)
        // Unknown fields must not break parsing.
        assertEquals("Alice", keys[2].name)
    }

    @Test
    fun createKeySendsNameInBody() {
        server.enqueue(
            MockResponse().setResponseCode(201)
                .setBody("""{"id":"3","name":"Key 4","accessUrl":"ss://xyz@1.2.3.4:443/?outline=1#Key%204"}"""),
        )
        val created = runBlocking { api.createKey(base, TrustMode.SystemTrust, "Key 4") }
        assertEquals("3", created.id)
        assertEquals("Key 4", created.name)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/SECRET/access-keys", req.path)
        assertEquals("""{"name":"Key 4"}""", req.body.readUtf8())
    }

    /** v1.0.3: restore recreates a key with the SAME password — the password
     *  must travel in the POST body. */
    @Test
    fun createKeyWithPasswordSendsPasswordInBody() {
        server.enqueue(
            MockResponse().setResponseCode(201)
                .setBody("""{"id":"5","name":"Alice","accessUrl":"ss://xyz@1.2.3.4:443/?outline=1#Alice","password":"old-password-1"}"""),
        )
        val created = runBlocking {
            api.createKey(base, TrustMode.SystemTrust, "Alice", "old-password-1")
        }
        assertEquals("5", created.id)
        assertEquals("old-password-1", created.password)
        val req = server.takeRequest()
        assertEquals("POST", req.method)
        assertEquals("/SECRET/access-keys", req.path)
        // JSONObject key order is not guaranteed — compare as parsed JSON.
        val sent = org.json.JSONObject(req.body.readUtf8())
        assertEquals("Alice", sent.getString("name"))
        assertEquals("old-password-1", sent.getString("password"))
    }

    /** v1.0.3: newer servers return the password in the list response. */
    @Test
    fun getKeysParsesPasswordField() {
        server.enqueue(
            MockResponse().setResponseCode(200).setBody(
                """{"accessKeys":[
                    {"id":"0","name":"Key 1","accessUrl":"ss://abc@1.2.3.4:443/?outline=1#Key%201","password":"pw-zero"},
                    {"id":"1","name":"Key 2","accessUrl":"ss://def@1.2.3.4:443/?outline=1#Key%202"}
                ]}""",
            ),
        )
        val keys = runBlocking { api.getKeys(base, TrustMode.SystemTrust) }
        assertEquals("pw-zero", keys[0].password)
        assertNull(keys[1].password) // old server: no password field
    }

    @Test
    fun renameKeySendsPut() {
        server.enqueue(MockResponse().setResponseCode(204))
        runBlocking { api.renameKey(base, TrustMode.SystemTrust, "1", "Bob") }
        val req = server.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("/SECRET/access-keys/1/name", req.path)
        assertEquals("""{"name":"Bob"}""", req.body.readUtf8())
    }

    @Test
    fun setDataLimitSendsBytes() {
        server.enqueue(MockResponse().setResponseCode(204))
        runBlocking { api.setDataLimit(base, TrustMode.SystemTrust, "1", 400_000_000_000L) }
        val req = server.takeRequest()
        assertEquals("PUT", req.method)
        assertEquals("/SECRET/access-keys/1/data-limit", req.path)
        assertEquals("""{"limit":{"bytes":400000000000}}""", req.body.readUtf8())
    }

    @Test
    fun removeDataLimitAndDeleteKey() {
        server.enqueue(MockResponse().setResponseCode(204))
        runBlocking { api.removeDataLimit(base, TrustMode.SystemTrust, "1") }
        val removeReq = server.takeRequest()
        assertEquals("DELETE", removeReq.method)
        assertEquals("/SECRET/access-keys/1/data-limit", removeReq.path)
        server.enqueue(MockResponse().setResponseCode(204))
        runBlocking { api.deleteKey(base, TrustMode.SystemTrust, "1") }
        val req = server.takeRequest()
        assertEquals("DELETE", req.method)
        assertEquals("/SECRET/access-keys/1", req.path)
    }

    @Test
    fun getTransferParsesMapAndToleratesFailure() {
        server.enqueue(
            MockResponse().setResponseCode(200)
                .setBody("""{"bytesTransferredByUserId":{"0":123456789,"2":987654321}}"""),
        )
        val map = runBlocking { api.getTransfer(base, TrustMode.SystemTrust) }
        assertEquals(123456789L, map["0"])
        assertEquals(987654321L, map["2"])
        assertNull(map["1"]) // absent key = no traffic entry

        server.enqueue(MockResponse().setResponseCode(500).setBody("boom"))
        assertTrue(runBlocking { api.getTransfer(base, TrustMode.SystemTrust) }.isEmpty())
    }

    @Test
    fun wrongSecretSurfacesAs404() {
        server.enqueue(MockResponse().setResponseCode(404).setBody("""{"code":"NotFound","message":"nope"}"""))
        assertThrows(WrongSecretException::class.java) {
            runBlocking { api.getServer(base, TrustMode.SystemTrust) }
        }
    }
}
