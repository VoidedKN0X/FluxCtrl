package com.vknxworks.fluxctrl.data

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.vknxworks.fluxctrl.AppContainer
import com.vknxworks.fluxctrl.data.crypto.DataKeyStore
import com.vknxworks.fluxctrl.data.crypto.SealedFile
import com.vknxworks.fluxctrl.data.crypto.openSealed
import com.vknxworks.fluxctrl.data.crypto.sealNew
import com.vknxworks.fluxctrl.data.flux.ConnState
import com.vknxworks.fluxctrl.data.flux.Rest
import com.vknxworks.fluxctrl.data.flux.WebPush
import com.vknxworks.fluxctrl.data.flux.WebPushKeys
import com.vknxworks.fluxctrl.data.flux.jsonOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.security.SecureRandom

/**
 * "Push through UnifiedPush", FluxCtrl for Linux's push through ntfy: Fluxer's own push (Web Push, RFC 8291) to a
 * UnifiedPush distributor on the phone (such as the ntfy app). FluxCtrl makes a P-256 key pair, registers the
 * distributor's endpoint with Fluxer as an `android_unified_push` device, and opens each encrypted push itself; Fluxer
 * decides what is pushed (your notification settings on the server). Nothing of FluxCtrl runs in the background.
 *
 * The UnifiedPush Android protocol (AND_2) is spoken directly: its connector library now needs Google's Tink, and
 * FluxCtrl stays Google-free. The keys and the registration token are sealed with the app's data key.
 */
class Push(private val app: AppContainer, private val keys: DataKeyStore) {
    sealed interface Status {
        data object Off : Status
        data object NoDistributor : Status
        data object Registering : Status
        data object Active : Status
        data class Failed(val why: String) : Status
    }

    val status = MutableStateFlow<Status>(Status.Off)
    private val ctx: Context get() = app.context
    private val file = File(app.context.filesDir, "push.bin")
    private val tmp = File(app.context.filesDir, "push.bin.tmp")

    /** What's kept: the Web Push keys, our registration token with the distributor, the distributor, the endpoint. */
    private data class State(val keys: WebPushKeys, val token: String, val distributor: String, val endpoint: String)

    private fun load(): State? {
        if (!file.exists()) return null
        return runCatching {
            val lines = String(keys.openSealed(file.readBytes()) ?: return null, Charsets.UTF_8).split('\n')
            State(WebPushKeys.fromSecret(lines[0])!!, lines[1], lines[2], lines.getOrElse(3) { "" })
        }.getOrNull()
    }

    private fun save(s: State?) {
        if (s == null) {
            file.delete()
            return
        }
        val sealed = keys.sealNew(listOf(s.keys.toSecret(), s.token, s.distributor, s.endpoint).joinToString("\n").toByteArray()) ?: return
        runCatching { SealedFile.writeAtomic(file, tmp, sealed) }
    }

    /** The UnifiedPush distributors on the phone (package names). */
    fun distributors(): List<String> =
        ctx.packageManager.queryBroadcastReceivers(Intent(ACTION_REGISTER), 0).map { it.activityInfo.packageName }.distinct().filter { it != ctx.packageName }

    /** Push is wanted: register with [distributor] (or the only one there is). */
    fun start(distributor: String? = null) {
        val list = distributors()
        val chosen = distributor?.takeIf { it in list } ?: load()?.distributor?.takeIf { it in list } ?: list.singleOrNull() ?: list.firstOrNull()
        if (chosen == null) {
            status.value = Status.NoDistributor
            return
        }
        val old = load()
        val s = if (old != null && old.distributor == chosen) old else State(old?.keys ?: WebPushKeys.generate(), newToken(), chosen, "")
        save(s)
        status.value = Status.Registering
        val i = Intent(ACTION_REGISTER).setPackage(chosen)
            .putExtra(EXTRA_TOKEN, s.token)
            .putExtra(EXTRA_APPLICATION, ctx.packageName)
            .putExtra(EXTRA_MESSAGE, "FluxCtrl")
            .putExtra(EXTRA_FEATURES, arrayListOf(FEATURE_BYTES_MESSAGE))
            // AND_2: the distributor checks who asks with this.
            .putExtra(EXTRA_APP, PendingIntent.getBroadcast(ctx, 0, Intent("org.unifiedpush.dummy_app"), PendingIntent.FLAG_IMMUTABLE))
        ctx.sendBroadcast(i)
        if (s.endpoint.isNotEmpty()) registerWithFluxer(s)
    }

    /** The push app (distributor) this phone registered with, or null when push isn't set up. */
    fun distributorPackage(): String? = load()?.distributor

    /** Push turned off or signed out: the distributor and Fluxer forget this phone. */
    fun stop(forget: Boolean) {
        val s = load()
        if (s != null) {
            ctx.sendBroadcast(Intent(ACTION_UNREGISTER).setPackage(s.distributor).putExtra(EXTRA_TOKEN, s.token))
            val sess = app.session.value
            if (sess != null && s.endpoint.isNotEmpty()) {
                val body = jsonOf("platform" to "android_unified_push", "token" to s.endpoint, "app_id" to "stable")
                sess.scope.launch { runCatching { sess.rest.post("/users/@me/mobile-devices/unregister", body) } }
            }
            if (!forget) save(s.copy(endpoint = ""))
        }
        if (forget) save(null)
        status.value = Status.Off
    }

    /** The distributor gave (or changed) our endpoint. */
    fun onNewEndpoint(token: String, endpoint: String) {
        val s = load() ?: return
        if (token != s.token || !endpoint.startsWith("https://") && !(com.vknxworks.fluxctrl.BuildConfig.DEBUG && endpoint.startsWith("http://"))) return
        val n = s.copy(endpoint = endpoint)
        save(n)
        registerWithFluxer(n)
    }

    fun onFailed(token: String, why: String) {
        if (load()?.token == token) status.value = Status.Failed(why)
    }

    fun onUnregistered(token: String) {
        val s = load() ?: return
        if (s.token != token) return
        save(s.copy(endpoint = ""))
        status.value = Status.Off
    }

    private fun registerWithFluxer(s: State) {
        val sess = app.session.value ?: app.ensureSession(background = true) ?: return
        val body = jsonOf(
            "platform" to "android_unified_push", "token" to s.endpoint, "encryption_key" to s.keys.publicB64(), "auth_secret" to s.keys.authB64(),
            "app_id" to "stable", "user_agent" to Rest.USER_AGENT,
        )
        sess.scope.launch {
            runCatching { sess.rest.post("/users/@me/mobile-devices", body) }
                .onSuccess { status.value = Status.Active }
                .onFailure { status.value = Status.Failed(ctx.getString(com.vknxworks.fluxctrl.R.string.err_network).takeIf { _ -> it is com.vknxworks.fluxctrl.data.flux.ApiError.Network } ?: (it.message ?: "")) }
        }
    }

    /** One push from the distributor: open it and show it (as FluxCtrl for Linux's handle_push). */
    fun onMessage(token: String, body: ByteArray, id: String?) {
        val s = load() ?: return
        if (token != s.token) return
        id?.let { ctx.sendBroadcast(Intent(ACTION_ACK).setPackage(s.distributor).putExtra(EXTRA_TOKEN, token).putExtra(EXTRA_MESSAGE_ID, it)) }
        val plain = WebPush.decrypt(s.keys, body) ?: return
        val prefs = app.settings.settings.value
        when (val p = WebPush.parse(plain)) {
            is WebPush.Push.Clear -> app.notifier.withdraw(p.channel)
            is WebPush.Push.Ring -> if (prefs.notifications && prefs.ring) app.notifier.ringFromPush(p.channel, p.caller)
            is WebPush.Push.Message -> {
                // While connected, the Gateway already brought it.
                val sess = app.session.value
                if (sess != null && !sess.paused && sess.conn.value == ConnState.Connected) return
                if (prefs.notifications) app.notifier.pushed(p.channel, p.title, p.body)
            }
            WebPush.Push.Other -> {}
        }
    }

    /** Debug builds only (the emulator test, no distributor there): act as if a distributor gave [endpoint]. */
    fun debugEndpoint(endpoint: String) {
        if (!com.vknxworks.fluxctrl.BuildConfig.DEBUG) return
        val s = load() ?: State(WebPushKeys.generate(), newToken(), "debug.distributor", "").also { save(it) }
        onNewEndpoint(s.token, endpoint)
    }

    /** Debug builds only: deliver a push body as the distributor would. */
    fun debugMessage(body: ByteArray) {
        if (!com.vknxworks.fluxctrl.BuildConfig.DEBUG) return
        load()?.let { onMessage(it.token, body, null) }
    }

    private fun newToken(): String = ByteArray(24).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }

    companion object {
        const val ACTION_REGISTER = "org.unifiedpush.android.distributor.REGISTER"
        const val ACTION_UNREGISTER = "org.unifiedpush.android.distributor.UNREGISTER"
        const val ACTION_ACK = "org.unifiedpush.android.distributor.MESSAGE_ACK"
        const val ACTION_NEW_ENDPOINT = "org.unifiedpush.android.connector.NEW_ENDPOINT"
        const val ACTION_MESSAGE = "org.unifiedpush.android.connector.MESSAGE"
        const val ACTION_UNREGISTERED = "org.unifiedpush.android.connector.UNREGISTERED"
        const val ACTION_FAILED = "org.unifiedpush.android.connector.REGISTRATION_FAILED"
        const val EXTRA_TOKEN = "token"
        const val EXTRA_APPLICATION = "application"
        const val EXTRA_APP = "app"
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_BYTES = "bytesMessage"
        const val EXTRA_MESSAGE_ID = "id"
        const val EXTRA_ENDPOINT = "endpoint"
        const val EXTRA_FEATURES = "features"
        const val FEATURE_BYTES_MESSAGE = "org.unifiedpush.android.distributor.feature.BYTES_MESSAGE"
    }
}
