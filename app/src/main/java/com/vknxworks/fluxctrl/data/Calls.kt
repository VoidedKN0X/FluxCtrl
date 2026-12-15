package com.vknxworks.fluxctrl.data

import android.content.Intent
import com.vknxworks.fluxctrl.AppContainer
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.call.CallActivity
import com.vknxworks.fluxctrl.call.CallService
import com.vknxworks.fluxctrl.data.flux.ChannelType
import com.vknxworks.fluxctrl.data.flux.bool
import com.vknxworks.fluxctrl.data.flux.get
import com.vknxworks.fluxctrl.data.flux.idOf
import com.vknxworks.fluxctrl.data.flux.jsonOf
import com.vknxworks.fluxctrl.data.flux.ring
import com.vknxworks.fluxctrl.data.flux.stopRinging
import com.vknxworks.fluxctrl.data.flux.str
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull

/**
 * Voice and video calls, as FluxCtrl for Linux makes them: FluxCtrl joins through the Gateway (Voice State Update) and
 * gets a LiveKit grant (Voice Server Update); the media then runs in the call screen, a web view with WebRTC running
 * the same call page as Linux's call window (LiveKit's own JavaScript client), which can reach nothing but the LiveKit
 * server of the grant. A call in Fluxer's peer-to-peer mode is moved to LiveKit when FluxCtrl joins, which any
 * participant may do. Main thread only.
 */
class Calls(private val app: AppContainer) {
    data class Active(
        val guild: Long?,
        val channel: Long,
        val title: String,
        val connection: String? = null,
        val mute: Boolean = false,
        val video: Boolean = false,
        /** The grant for the call page (JSON text), once the server gave one. */
        val grant: String? = null,
        /** Moving a peer-to-peer call to LiveKit. */
        val leavingP2p: Boolean = false,
    )

    /** The call you're in (null: none). The call screen follows it and closes when it goes. */
    val active = MutableStateFlow<Active?>(null)

    fun activeIn(channel: Long): Boolean = active.value?.channel == channel

    /** Joins the voice of a direct message or group (starting and ringing the call when there is none) or a voice channel. */
    fun join(s: Session, channel: Long) {
        app.notifier.callEnded(channel)
        if (!s.rest.instance.voice) {
            app.toast(app.context.getString(R.string.voice_off))
            return
        }
        active.value?.let { a ->
            if (a.channel == channel) showScreen() else app.toast(app.context.getString(R.string.already_in_call))
            return
        }
        val ch = s.store.channels[channel] ?: return
        val private = ch.isPrivate()
        val title = if (ch.guildId != null) s.store.channelName(channel) else s.store.channelName(channel)
        active.value = Active(ch.guildId, channel, title)
        s.voiceState(ch.guildId, channel, null, mute = false, video = false)
        if (private && !s.store.calls.containsKey(channel)) {
            s.scope.launch { runCatching { s.rest.ring(channel) }.onFailure { app.toast(it.message ?: "") } }
        }
        app.toast(app.context.getString(R.string.joining_call))
    }

    /** Declines a ringing call (it stops ringing for you). */
    fun decline(channel: Long) {
        app.notifier.callEnded(channel)
        val s = app.session.value ?: app.ensureSession(background = true) ?: return
        s.scope.launch { runCatching { s.rest.stopRinging(channel, s.me()) } }
    }

    /** Leaves the call (the call screen closes). */
    fun leave() {
        val a = active.value ?: return
        active.value = null
        app.session.value?.voiceState(a.guild, null, a.connection, mute = false, video = false)
        runCatching { app.context.stopService(Intent(app.context, CallService::class.java)) }
    }

    /** What the call page reports: microphone or camera switched, left, an error. */
    fun onPage(ev: JsonElement) {
        val a = active.value ?: return
        when (ev["ev"].str()) {
            "mute", "video" -> {
                val on = ev["on"].bool() ?: false
                val n = if (ev["ev"].str() == "mute") a.copy(mute = on) else a.copy(video = on)
                active.value = n
                app.session.value?.voiceState(n.guild, n.channel, n.connection, n.mute, n.video)
            }
            "left" -> leave()
            "error" -> ev["msg"].str()?.let { app.toast(app.context.getString(R.string.call_error, it)) }
        }
    }

    /** Opcode 12: a refused join. */
    fun onGatewayError(s: Session, code: String, message: String) {
        val a = active.value
        if (code == "VOICE_P2P_CONSENT_REQUIRED") {
            // Join the mesh, then move the call to LiveKit (FluxCtrl speaks LiveKit only).
            if (a != null) {
                active.value = a.copy(leavingP2p = true)
                s.voiceState(a.guild, a.channel, null, mute = false, video = false, p2p = true)
            }
            return
        }
        if (!code.startsWith("VOICE_")) return
        active.value = null
        val ctx = app.context
        app.toast(
            when (code) {
                "VOICE_PERMISSION_DENIED" -> ctx.getString(R.string.voice_denied)
                "VOICE_CHANNEL_FULL" -> ctx.getString(R.string.voice_full)
                "VOICE_E2EE_REQUIRED" -> ctx.getString(R.string.voice_e2ee)
                "VOICE_ACCOUNT_VERIFICATION_REQUIRED" -> ctx.getString(R.string.voice_verify)
                "VOICE_UNCLAIMED_ACCOUNT" -> ctx.getString(R.string.voice_unclaimed)
                "VOICE_TOKEN_FAILED" -> ctx.getString(R.string.voice_token_failed)
                else -> ctx.getString(R.string.couldnt_join, message)
            },
        )
    }

    /** Voice Server Update: our grant. */
    fun onVoiceServer(s: Session, d: JsonElement) {
        val a = active.value ?: return
        val cid = d.idOf("channel_id") ?: return
        if (cid != a.channel) return
        val conn = d["connection_id"].str()
        active.value = a.copy(connection = conn)
        // A peer-to-peer grant: move the call to LiveKit, a LiveKit grant follows.
        if (d["p2p"].bool() == true) {
            if (s.store.channels[cid]?.rtcP2p == true) {
                app.toast(app.context.getString(R.string.voice_p2p_only))
                leave()
                return
            }
            s.voiceState(a.guild, cid, conn, mute = false, video = false, p2p = false)
            return
        }
        val endpoint = d["endpoint"].str() ?: return
        val token = d["token"].str() ?: return
        val names = HashMap<String, Any?>()
        for ((id, u) in s.store.users) names[id.toString()] = s.store.displayName(a.guild, id)
        names[s.me().toString()] = s.store.me.displayName()
        val dark = (app.context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) == android.content.res.Configuration.UI_MODE_NIGHT_YES
        val kind = s.store.channels[cid]?.kind
        val title = if (kind == ChannelType.VOICE) s.store.channelName(cid) else s.store.channelName(cid)
        val grant = jsonOf(
            "cmd" to "grant", "endpoint" to endpoint, "token" to token, "e2ee_key" to (d["e2ee_key"] ?: JsonNull),
            "title" to title, "names" to names, "lang" to com.vknxworks.fluxctrl.data.flux.Rest.lang(), "theme" to if (dark) "dark" else "light",
        )
        active.value = active.value?.copy(grant = grant.toString(), title = title)
        showScreen()
    }

    /** Opens (or brings back) the call screen. */
    fun showScreen() {
        app.context.startActivity(Intent(app.context, CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP))
    }
}
