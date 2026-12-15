package com.vknxworks.fluxctrl.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Bundle
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import com.vknxworks.fluxctrl.BuildConfig
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.flux.PlainJson
import com.vknxworks.fluxctrl.data.flux.get
import com.vknxworks.fluxctrl.data.flux.str
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.json.JSONObject

/**
 * The call screen: a web view with WebRTC running the bundled call page, the same one FluxCtrl for Linux's call window
 * shows (LiveKit's own JavaScript client, Apache-2.0), with everyone's camera or initials, who's speaking, microphone,
 * camera (front/back), speaker and leave. The page is served from the app (https://appassets.androidplatform.net,
 * never from the network) under a Content Security Policy that lets it reach nothing but the LiveKit server of the
 * grant; it never navigates anywhere. The microphone (and the camera, when you turn it on) are asked for only now.
 */
class CallActivity : ComponentActivity() {
    private var web: WebView? = null
    private var loadedGrant: String? = null
    private var pendingPermission: PermissionRequest? = null
    private var audioMode: Int? = null

    private val askMic = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) container.toast(getString(R.string.mic_denied))
        startPage()
    }

    private val askCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> answerPermission() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // "Hide in screenshots" and the app lock's blank Recents card hold here too.
        val prefs = container.settings.settings.value
        if (prefs.hideScreenshots) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setRecentsScreenshotEnabled(!(prefs.hideRecents || container.vault.enabled))
        if (container.calls.active.value?.grant == null) {
            finish()
            return
        }
        // Back keeps the call going (the ongoing-call notification brings this screen back); Leave ends it.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                moveTaskToBack(true)
            }
        })
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startPage() else askMic.launch(Manifest.permission.RECORD_AUDIO)
        lifecycleScope.launch {
            container.calls.active.collectLatest { a ->
                if (a == null) {
                    finishAndRemoveTask()
                    return@collectLatest
                }
                val g = a.grant
                if (g != null && loadedGrant != null && g != loadedGrant) {
                    loadedGrant = g
                    web?.evaluateJavascript("window.fluxctrl && window.fluxctrl.grant(${JSONObject.quote(g)})", null)
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun startPage() {
        if (web != null || isFinishing) return
        val grant = container.calls.active.value?.grant ?: run { finish(); return }
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            runCatching { startForegroundService(Intent(this, CallService::class.java)) }
        }
        speaker(true)
        val endpoint = PlainJson.parseToJsonElement(grant)["endpoint"].str().orEmpty()
        val host = endpoint.substringAfter("://").substringBefore('/')
        val csp = csp(host)
        val w = WebView(this)
        w.setBackgroundColor(android.graphics.Color.BLACK)
        w.settings.apply {
            javaScriptEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = false
            allowContentAccess = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            cacheMode = WebSettings.LOAD_NO_CACHE
            domStorageEnabled = false
            databaseEnabled = false
            setGeolocationEnabled(false)
        }
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        w.addJavascriptInterface(Bridge(), "fluxAndroid")
        w.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = !request.url.toString().startsWith(ORIGIN)

            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                val url = request.url.toString()
                if (!url.startsWith(ORIGIN)) return null
                val path = url.removePrefix(ORIGIN).substringBefore('?')
                val mime = when {
                    path.endsWith(".html") -> "text/html"
                    path.endsWith(".js") -> "text/javascript"
                    path.endsWith(".css") -> "text/css"
                    else -> return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), null)
                }
                if (path !in ASSETS) return WebResourceResponse("text/plain", "utf-8", 404, "Not Found", emptyMap(), null)
                return runCatching {
                    WebResourceResponse(mime, "utf-8", 200, "OK", mapOf("Content-Security-Policy" to csp, "Cache-Control" to "no-store"), assets.open("call/$path"))
                }.getOrNull()
            }
        }
        w.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                // The origin is scheme and host only (https://appassets.androidplatform.net/), not the page's path.
                if (request.origin.scheme != "https" || request.origin.host != HOST) {
                    request.deny()
                    return
                }
                pendingPermission?.deny()
                pendingPermission = request
                val wantsCamera = PermissionRequest.RESOURCE_VIDEO_CAPTURE in request.resources
                if (wantsCamera && checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) askCamera.launch(Manifest.permission.CAMERA) else answerPermission()
            }
        }
        setContentView(w)
        web = w
        loadedGrant = grant
        w.loadUrl("${ORIGIN}index.html")
    }

    /** Microphone and camera for the page, as far as Android allows them; nothing else. */
    private fun answerPermission() {
        val r = pendingPermission ?: return
        pendingPermission = null
        val ok = r.resources.filter {
            (it == PermissionRequest.RESOURCE_AUDIO_CAPTURE && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) ||
                (it == PermissionRequest.RESOURCE_VIDEO_CAPTURE && checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
        }
        if (ok.isEmpty()) r.deny() else r.grant(ok.toTypedArray())
    }

    /** Calls go to the loudspeaker (as on the Linux phone), in the phone's communication mode. */
    private fun speaker(on: Boolean) {
        val am = getSystemService(AudioManager::class.java) ?: return
        runCatching {
            if (on) {
                if (audioMode == null) audioMode = am.mode
                am.mode = AudioManager.MODE_IN_COMMUNICATION
                am.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { am.setCommunicationDevice(it) }
            } else {
                am.clearCommunicationDevice()
                audioMode?.let { am.mode = it }
                audioMode = null
            }
        }
    }

    private inner class Bridge {
        @JavascriptInterface
        fun postMessage(text: String) {
            val v = runCatching { PlainJson.parseToJsonElement(text) }.getOrNull() ?: return
            runOnUiThread {
                if (v["ev"].str() == "ready") {
                    val g = loadedGrant ?: return@runOnUiThread
                    web?.evaluateJavascript("window.fluxctrl && window.fluxctrl.grant(${JSONObject.quote(g)})", null)
                    return@runOnUiThread
                }
                container.calls.onPage(v)
            }
        }
    }

    override fun onDestroy() {
        speaker(false)
        web?.apply {
            evaluateJavascript("window.fluxctrl && window.fluxctrl.quit()", null)
            removeJavascriptInterface("fluxAndroid")
            destroy()
        }
        web = null
        // The screen went (closed from Recents, or the system ended it): the call ends with it.
        if (isFinishing) container.calls.leave()
        super.onDestroy()
    }

    companion object {
        const val HOST = "appassets.androidplatform.net"
        const val ORIGIN = "https://$HOST/call/"
        private val ASSETS = setOf("index.html", "android.js", "call.js", "call.css", "livekit-client.umd.js", "livekit-client.e2ee.worker.js")

        /** The Content Security Policy: the app's own pages, and the LiveKit server of the grant. */
        fun csp(host: String): String {
            // Debug builds may also use a local LiveKit dev server without TLS.
            val net = if (host.isEmpty()) "" else " wss://$host https://$host" + if (BuildConfig.DEBUG) " ws://$host http://$host" else ""
            val o = "https://appassets.androidplatform.net"
            return "default-src $o blob: data:; script-src $o 'unsafe-eval' blob:; style-src $o 'unsafe-inline'; img-src $o blob: data:; media-src $o blob: mediastream:; connect-src $o blob: data:$net; worker-src $o blob:; frame-src 'none'; object-src 'none'"
        }
    }
}
