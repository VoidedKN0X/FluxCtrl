package com.vknxworks.fluxctrl.data.flux

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.util.Base64
import java.util.concurrent.atomic.AtomicInteger

/**
 * The HTTP client against a local stand-in of a Fluxer server (made-up data only): discovery, the headers, waiting
 * out a 429, Fluxer's ALTCHA proof of work solved and the request sent again (checked as fluxmock.py checks it), a
 * refused token, validation errors, and attachments as multipart payload_json + files[i].
 */
class RestTest {
    private lateinit var server: HttpServer
    private lateinit var rest: Rest
    private lateinit var base: String
    private val calls = AtomicInteger()
    private val seen = mutableListOf<Map<String, String>>()
    private val nonce = ByteArray(16) { (it * 7).toByte() }
    private val salt = ByteArray(16) { (it + 3).toByte() }

    private fun reply(x: HttpExchange, status: Int, body: String) {
        x.responseHeaders.add("Content-Type", "application/json")
        val b = body.toByteArray()
        x.sendResponseHeaders(status, if (b.isEmpty()) -1 else b.size.toLong())
        if (b.isNotEmpty()) x.responseBody.use { it.write(b) } else x.close()
    }

    private fun remember(x: HttpExchange) = synchronized(seen) { seen += x.requestHeaders.mapValues { it.value.first() }.mapKeys { it.key.lowercase() } + ("body" to String(x.requestBody.readBytes(), Charsets.ISO_8859_1)) + ("path" to x.requestURI.toString()) }

    private fun challenge(): String {
        val key = Altcha.derive(nonce, 123, salt, 50, 32)
        return """{"parameters":{"algorithm":"PBKDF2/SHA-256","nonce":"${Altcha.toHex(nonce)}","salt":"${Altcha.toHex(salt)}","cost":50,"keyLength":32,"keyPrefix":"${Altcha.toHex(key.copyOf(2))}"},"signature":"sig"}"""
    }

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        base = "http://127.0.0.1:${server.address.port}"
        server.createContext("/.well-known/fluxer") { x ->
            reply(x, 200, """{"endpoints":{"api":"$base/api","gateway":"ws://127.0.0.1:${server.address.port}/gateway","media":"$base/media"},"features":{"voice_enabled":true}}""")
        }
        server.createContext("/api/v1/users/@me") { x ->
            remember(x)
            if (calls.incrementAndGet() == 1) reply(x, 429, """{"code":"RATE_LIMITED","message":"slow","retry_after":0.2}""")
            else reply(x, 200, """{"id":"42","username":"tester","global_name":"Test"}""")
        }
        server.createContext("/api/v1/auth/login") { x ->
            remember(x)
            val tok = x.requestHeaders.getFirst("X-Captcha-Token")
            if (tok == null) {
                reply(x, 400, """{"code":"CAPTCHA_REQUIRED","message":"Captcha required","altcha_challenge":${challenge()}}""")
                return@createContext
            }
            val v = PlainJson.parseToJsonElement(String(Base64.getDecoder().decode(tok)))
            val c = v["solution"]["counter"].long()!!
            val ok = Altcha.toHex(Altcha.derive(nonce, c, salt, 50, 32)) == v["solution"]["derivedKey"].str() && v["challenge"]["signature"].str() == "sig"
            val body = PlainJson.parseToJsonElement(String(seen.last()["body"]!!.toByteArray(Charsets.ISO_8859_1)))
            when {
                !ok -> reply(x, 400, """{"code":"INVALID_CAPTCHA","message":"bad"}""")
                body["password"].str() != "right" -> reply(x, 400, """{"code":"INVALID_FORM_BODY","message":"Input validation failed","errors":[{"path":"login","code":"INVALID_LOGIN_OR_PASSWORD","message":"Wrong login."}]}""")
                else -> reply(x, 200, """{"token":"flx_test","user_id":"42"}""")
            }
        }
        server.createContext("/api/v1/channels/7/messages") { x ->
            remember(x)
            reply(x, 200, """{"id":"900","channel_id":"7","author":{"id":"42","username":"tester"},"content":"hi","type":0,"nonce":"55"}""")
        }
        server.createContext("/api/v1/users/@me/mentions") { x ->
            remember(x)
            reply(x, 401, between ?: """{"code":"UNAUTHORIZED","message":"Unauthorized"}""")
        }
        server.start()
        rest = Rest(Instance(origin = base, api = "$base/api", media = "$base/media"), "token.for-tests-only", OkHttpClient())
    }

    /** What answers 401 instead of the server. */
    @Volatile private var between: String? = null

    @After
    fun stop() = server.stop(0)

    @Test
    fun discovery() = runBlocking {
        val i = Rest.discover(OkHttpClient(), base)
        assertEquals("$base/api", i.api)
        assertTrue(i.voice)
        // Only scheme, host and port count.
        assertEquals("$base/api", Rest.discover(OkHttpClient(), "$base/app/x").api)
        try {
            Rest.discover(OkHttpClient(), "http://127.0.0.1:1")
            fail()
        } catch (e: ApiError.Network) {
        }
    }

    @Test
    fun headersAndRateLimit() = runBlocking {
        val t0 = System.currentTimeMillis()
        val me = rest.me()
        assertEquals("tester", me.username)
        assertEquals(2, calls.get())
        assertTrue("waited for retry_after", System.currentTimeMillis() - t0 >= 200)
        val h = seen.last()
        assertEquals("token.for-tests-only", h["authorization"])
        assertEquals("channel_threads", h["x-fluxer-features"])
        assertTrue(h["user-agent"]!!.startsWith("FluxCtrl/"))
    }

    @Test
    fun proofOfWorkAndValidation() = runBlocking {
        val anon = Rest(rest.instance, "", OkHttpClient())
        val v = anon.login("tester", "right")
        assertEquals("flx_test", v["token"].str())
        val h = seen.last()
        assertTrue(h.containsKey("x-captcha-token"))
        assertTrue(h.containsKey("x-fluxer-client-properties"))
        // No token yet: no Authorization header.
        assertTrue(!h.containsKey("authorization"))
        try {
            anon.login("tester", "wrong")
            fail()
        } catch (e: ApiError.Http) {
            assertEquals("INVALID_LOGIN_OR_PASSWORD", e.fieldCode())
            assertEquals("Wrong login.", e.fieldMessage())
        }
    }

    @Test
    fun sendWithFiles() = runBlocking {
        val m = rest.send(7, "hi", ReplyTo(5, 7, null, false), listOf(Upload("a.txt", "hello".toByteArray(), "text/plain")), emptyList(), false, "55")
        assertEquals(900L, m?.id)
        val h = seen.last()
        assertTrue(h["content-type"]!!.startsWith("multipart/form-data"))
        val body = h["body"]!!
        assertTrue(body.contains("name=\"payload_json\""))
        assertTrue(body.contains("name=\"files[0]\"; filename=\"a.txt\""))
        assertTrue(body.contains("\"attachments\":[{\"id\":0,\"filename\":\"a.txt\"}]"))
        assertTrue(body.contains("\"replied_user\":false"))
        // Without files: plain JSON.
        rest.send(7, "plain", null, emptyList(), emptyList(), false, "56")
        val p = PlainJson.parseToJsonElement(seen.last()["body"]!!)
        assertEquals("plain", p["content"].str())
        assertEquals("56", p["nonce"].str())
    }

    @Test
    fun refusedToken() = runBlocking {
        var told = false
        rest.onUnauthorized = { told = true }
        try {
            rest.mentions()
            fail()
        } catch (e: ApiError.Unauthorized) {
        }
        assertTrue(told)
    }

    /** A proxy's or a hotel's own 401 says nothing about the sign-in, so it stays. */
    @Test
    fun aRefusalOfSomethingInBetweenKeepsTheSignIn() = runBlocking {
        var told = false
        rest.onUnauthorized = { told = true }
        for (body in listOf("<html>Sign in to the network</html>", "", """{"message":"Unauthorized"}""")) {
            between = body
            try {
                rest.mentions()
                fail()
            } catch (e: ApiError.Decode) {
            }
        }
        assertFalse(told)
    }
}
