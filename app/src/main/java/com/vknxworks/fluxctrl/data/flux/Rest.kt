package com.vknxworks.fluxctrl.data.flux

import com.vknxworks.fluxctrl.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class ApiError(msg: String) : Exception(msg) {
    /** The token isn't valid any more (signed out elsewhere, changed password). */
    class Unauthorized : ApiError("signed out: sign in again")

    /** An error answer: status, Fluxer's error code (`INVALID_FORM_BODY`…), its message and the whole body. */
    class Http(val status: Int, val code: String, val text: String, val body: JsonElement = JsonNull) : ApiError(if (text.isEmpty()) "the server answered $status" else text) {
        /** The first validation error's code (`INVALID_LOGIN_OR_PASSWORD`…). */
        fun fieldCode(): String? = body["errors"].arr().firstNotNullOfOrNull { it["code"].str() }

        /** The first validation error's own message. */
        fun fieldMessage(): String? = body["errors"].arr().firstNotNullOfOrNull { it["message"].str() }
    }

    /** The proof-of-work check couldn't be solved. */
    class CaptchaNeeded : ApiError("the sign-in check wasn't solved")

    /** Too many retries after rate limits. */
    class RateLimited : ApiError("the server is rate limiting: try again in a moment")
    open class Network(why: String) : ApiError("couldn't reach the server ($why)")

    /** A change went out and no answer came: it isn't known whether the server carried it out. */
    class NoAnswer : Network("no answer")
    /** A typed http:// address: this app only goes over HTTPS. */
    class HttpsOnly : ApiError("https only")
    class Decode(why: String) : ApiError("the server sent something unexpected ($why)")
}

/** A file to send: name, type and bytes. */
data class Upload(val filename: String, val data: ByteArray, val mime: String = "application/octet-stream", var spoiler: Boolean = false, val description: String? = null) {
    fun name(): String = if (spoiler && !filename.startsWith("SPOILER_")) "SPOILER_$filename" else filename
}

/**
 * Requests to Fluxer's HTTP API (docs.fluxer.com/http-api): `{api}/v1`, the session token, the features FluxCtrl
 * understands, the phone's language; Fluxer's ALTCHA proof of work solved by itself and the request sent again; rate
 * limits waited out (a few times). A port of FluxCtrl for Linux's api/mod.rs.
 */
class Rest(
    val instance: Instance,
    @Volatile var token: String,
    base: OkHttpClient,
) {
    // Requests with your token never follow a "go to this other address" answer: the token stays with your server's API.
    val client: OkHttpClient = base.newBuilder().followRedirects(false).followSslRedirects(false).connectTimeout(15, TimeUnit.SECONDS).readTimeout(120, TimeUnit.SECONDS).writeTimeout(600, TimeUnit.SECONDS).build()

    /** Called when the server says the token is no longer valid. */
    @Volatile
    var onUnauthorized: (() -> Unit)? = null

    sealed interface Body {
        data object None : Body
        data class Json(val v: JsonElement) : Body

        /** payload_json plus files[i] (how Fluxer takes attachments). */
        data class Multipart(val payload: JsonElement, val files: List<Upload>) : Body
    }

    suspend fun get(path: String) = request("GET", path, Body.None)
    suspend fun post(path: String, body: JsonElement = jsonOf()) = request("POST", path, Body.Json(body))
    suspend fun patch(path: String, body: JsonElement) = request("PATCH", path, Body.Json(body))
    suspend fun put(path: String, body: JsonElement? = null) = request("PUT", path, if (body != null) Body.Json(body) else Body.None)
    suspend fun delete(path: String) = request("DELETE", path, Body.None)

    /** One request: solves an ALTCHA challenge and waits out a rate limit by itself (a few times). */
    suspend fun request(method: String, path: String, body: Body, extra: Map<String, String> = emptyMap()): JsonElement {
        var captcha: String? = null
        for (attempt in 0 until 5) {
            val rb: RequestBody? = when (body) {
                Body.None -> if (method == "GET" || method == "DELETE") null else ByteArray(0).toRequestBody(null)
                is Body.Json -> body.v.toString().toRequestBody(JSON)
                is Body.Multipart -> MultipartBody.Builder().setType(MultipartBody.FORM).apply {
                    addFormDataPart("payload_json", body.payload.toString())
                    body.files.forEachIndexed { i, f -> addFormDataPart("files[$i]", f.name(), f.data.toRequestBody(f.mime.toMediaTypeOrNull())) }
                }.build()
            }
            // What only asks for something may go again by itself; a change goes out once.
            val once = if (method == "GET" || path in READS) null else Once(rb ?: ByteArray(0).toRequestBody(null))
            val b = Request.Builder().url(instance.api + "/v1" + path).method(method, once ?: rb)
                .header("User-Agent", USER_AGENT)
                .header("X-Fluxer-Features", FEATURES)
                .header("Accept-Language", lang())
            if (token.isNotEmpty()) b.header("Authorization", token)
            for ((k, v) in extra) b.header(k, v)
            captcha?.let { b.header("X-Captcha-Token", it) }
            val (status, json, retryHeader) = withContext(Dispatchers.IO) {
                try {
                    (if (once != null) client.forChanges() else client).newCall(b.build()).execute().use { resp ->
                        val bytes = resp.body?.bytes() ?: ByteArray(0)
                        val json: JsonElement = if (bytes.isEmpty()) JsonNull else runCatching { PlainJson.parseToJsonElement(String(bytes)) }.getOrDefault(JsonNull)
                        // A page from something in between (a proxy's sign-in) isn't the server's answer, also with "200 OK".
                        if (once != null && resp.isSuccessful && String(bytes).trimStart().startsWith("<")) throw ApiError.Decode("a web page")
                        Triple(resp.code, json, resp.header("retry-after")?.toDoubleOrNull())
                    }
                } catch (e: IOException) {
                    throw if (once?.sent == true && mayBeDone(path)) ApiError.NoAnswer() else ApiError.Network(short(e))
                }
            }
            if (status in 200..299) return json
            val code = json["code"].str() ?: ""
            val message = json["message"].str() ?: ""
            // The proof-of-work check: solve it and send the same request again.
            if (status == 400 && (code == "CAPTCHA_REQUIRED" || code == "INVALID_CAPTCHA") && attempt < 3) {
                val ch = json["altcha_challenge"]
                if (ch != null) {
                    captcha = runInterruptible(Dispatchers.Default) { Altcha.solve(ch) } ?: throw ApiError.CaptchaNeeded()
                    continue
                }
            }
            if ((status == 429 || status == 503) && attempt < 4 && !code.startsWith("IP_AUTHORIZATION") && code != "EMAIL_CODE_RESEND_COOLDOWN") {
                val wait = (json["retry_after"].double() ?: retryHeader ?: 1.0).coerceIn(0.05, 30.0)
                delay((wait * 1000).toLong())
                continue
            }
            if (status == 401 && token.isNotEmpty()) {
                // Only the server's own no ends the sign-in: a proxy, a VPN or a hotel's Wi-Fi in between can answer 401 too.
                if (code.isEmpty()) throw ApiError.Decode("a 401 that isn't the server's")
                onUnauthorized?.invoke()
                throw ApiError.Unauthorized()
            }
            throw ApiError.Http(status, code, message, json)
        }
        throw ApiError.RateLimited()
    }

    /** Downloads media (avatars, attachments, emoji). Attachments the API serves itself need the token. */
    suspend fun fetch(url: String): ByteArray = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url).header("User-Agent", USER_AGENT)
        if (url.startsWith(instance.api) && token.isNotEmpty()) b.header("Authorization", token)
        try {
            client.newCall(b.build()).execute().use { r ->
                if (!r.isSuccessful) throw ApiError.Http(r.code, "", "")
                r.body?.bytes() ?: ByteArray(0)
            }
        } catch (e: IOException) {
            throw ApiError.Network(short(e))
        }
    }

    companion object {
        private val JSON = "application/json".toMediaType()

        /** These are a POST, but only ask for something. */
        private val READS = setOf("/search/messages", "/users/@me/preload-messages")

        /** Whether an unanswered change may have been carried out: a sign-in just didn't work. */
        internal fun mayBeDone(path: String) = !path.startsWith("/auth/")
        val USER_AGENT = "FluxCtrl/${BuildConfig.VERSION_NAME.substringBefore('-')} (Android)"

        /** What every request declares it understands (threads and forums; FluxCtrl hides stages). */
        const val FEATURES = "channel_threads"

        fun lang(): String = when (val l = Locale.getDefault().language) {
            "nl", "fr", "de" -> l
            else -> "en"
        }

        /** X-Fluxer-Client-Properties at sign-in. */
        fun clientProperties(): String = Base64.getEncoder().encodeToString(jsonOf("os" to "Android", "browser" to "FluxCtrl", "device" to "phone").toString().toByteArray())

        /** A network error without addresses. */
        fun short(e: IOException): String = when (e) {
            is SocketTimeoutException -> "timed out"
            is java.net.ConnectException, is java.net.UnknownHostException -> "no connection"
            else -> (e.message ?: e.javaClass.simpleName).substringBefore(" for url")
        }

        /** Reads `/.well-known/fluxer` of what you typed. */
        suspend fun discover(http: OkHttpClient, input: String): Instance {
            val origin = Instance.normalise(input)
            val v = withContext(Dispatchers.IO) {
                try {
                    http.newCall(Request.Builder().url("$origin/.well-known/fluxer").header("User-Agent", USER_AGENT).build()).execute().use { r ->
                        if (!r.isSuccessful) throw ApiError.Http(r.code, "NOT_FLUXER", "")
                        runCatching { PlainJson.parseToJsonElement(r.body?.string() ?: "") }.getOrNull() ?: throw ApiError.Http(404, "NOT_FLUXER", "")
                    }
                } catch (e: java.net.UnknownServiceException) {
                    // Android refuses plain HTTP for this app, before anything is sent.
                    throw if (origin.startsWith("http://")) ApiError.HttpsOnly() else ApiError.Network(short(e))
                } catch (e: IOException) {
                    throw ApiError.Network(short(e))
                } catch (e: IllegalArgumentException) {
                    throw ApiError.Http(404, "NOT_FLUXER", "")
                }
            }
            return Instance.parse(origin, v) ?: throw ApiError.Http(404, "NOT_FLUXER", "")
        }
    }
}
