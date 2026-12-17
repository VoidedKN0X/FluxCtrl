package com.vknxworks.fluxctrl.notify

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.flux.send
import kotlinx.coroutines.launch

/**
 * "Run in the background": FluxCtrl keeps its own Gateway connection open while you're away (as FluxCtrl for Linux's
 * "Stay connected"; no Google push), which Android only allows from a foreground service (its notification sits
 * quietly at the bottom of the shade). The connection identifies without typing, presence and member-list traffic
 * when it starts without a window; its only regular wake-up is the Gateway's heartbeat (about every 41 s); no wake
 * lock is held, and a dropped connection resumes when the network comes back. Runs only while the switch and
 * notifications are on and you're signed in.
 */
class BackgroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        goForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        goForeground()
        val c = container
        if (!c.keepsRunning()) {
            stopSelf()
            return START_NOT_STICKY
        }
        c.mainHandler.post { c.ensureSession(background = true) }
        return START_STICKY
    }

    private fun goForeground() {
        runCatching { startForeground(Notifier.SERVICE_ID, container.notifier.serviceNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE) }
            .onFailure { stopSelf() }
    }
}

/** After a restart (or an update), the background connection comes back while it's turned on. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        context.container.applyBackground()
    }
}

/** Mark as read and Reply on a message notification, Decline on a ringing call. */
class ActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val channel = intent.getLongExtra(EXTRA_CHANNEL, 0L)
        if (channel == 0L) return
        val c = context.container
        when (intent.action) {
            MARK_READ -> {
                c.notifier.withdraw(channel)
                (c.session.value ?: c.ensureSession(background = true))?.ack(channel)
            }
            REPLY -> {
                if (c.vault.enabled) return
                val text = android.app.RemoteInput.getResultsFromIntent(intent)?.getCharSequence(KEY_REPLY)?.toString()?.trim().orEmpty()
                val s = c.session.value ?: c.ensureSession(background = true) ?: return
                if (text.isEmpty()) return
                val pending = goAsync()
                s.scope.launch {
                    val ok = runCatching { s.rest.send(channel, text, null, emptyList(), emptyList(), false, com.vknxworks.fluxctrl.data.flux.Snowflake.nonce()) }.isSuccess
                    if (ok) {
                        c.notifier.withdraw(channel)
                        s.ack(channel)
                    } else {
                        c.toast(context.getString(com.vknxworks.fluxctrl.R.string.reply_failed))
                    }
                    pending.finish()
                }
            }
            DECLINE -> c.calls.decline(channel)
        }
    }

    companion object {
        const val MARK_READ = "com.vknxworks.fluxctrl.MARK_READ"
        const val REPLY = "com.vknxworks.fluxctrl.REPLY"
        const val DECLINE = "com.vknxworks.fluxctrl.DECLINE"
        const val EXTRA_CHANNEL = "channel"
        const val KEY_REPLY = "reply"
    }
}

/**
 * Broadcasts from the UnifiedPush distributor (exported: the distributor is another app). Only the registration token
 * FluxCtrl gave the distributor is accepted, and a push only shows when it opens with FluxCtrl's own key.
 */
class PushReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val p = context.container.push
        val token = intent.getStringExtra(com.vknxworks.fluxctrl.data.Push.EXTRA_TOKEN) ?: return
        // Only the push app FluxCtrl registered with may talk to this receiver. A sender that shows who it is
        // (Android 14+, when the sender shares it) and is another app is turned away; one that doesn't show it
        // still has to know the registration token, which every handler below checks.
        val sender = sentFromPackage
        if (sender != null && sender != p.distributorPackage() && !(com.vknxworks.fluxctrl.BuildConfig.DEBUG && sender == "com.android.shell")) return
        when (intent.action) {
            com.vknxworks.fluxctrl.data.Push.ACTION_NEW_ENDPOINT -> intent.getStringExtra(com.vknxworks.fluxctrl.data.Push.EXTRA_ENDPOINT)?.let { p.onNewEndpoint(token, it) }
            com.vknxworks.fluxctrl.data.Push.ACTION_MESSAGE -> {
                // Debug builds only: a base64 body (adb can't send byte arrays) for the emulator test.
                val debug = if (com.vknxworks.fluxctrl.BuildConfig.DEBUG) intent.getStringExtra("b64")?.let { java.util.Base64.getDecoder().decode(it) } else null
                if (debug != null && intent.getBooleanExtra("debug", false)) {
                    p.debugMessage(debug)
                    return
                }
                val bytes = intent.getByteArrayExtra(com.vknxworks.fluxctrl.data.Push.EXTRA_BYTES) ?: debug ?: return
                p.onMessage(token, bytes, intent.getStringExtra(com.vknxworks.fluxctrl.data.Push.EXTRA_MESSAGE_ID))
            }
            com.vknxworks.fluxctrl.data.Push.ACTION_UNREGISTERED -> p.onUnregistered(token)
            com.vknxworks.fluxctrl.data.Push.ACTION_FAILED -> p.onFailed(token, intent.getStringExtra(com.vknxworks.fluxctrl.data.Push.EXTRA_MESSAGE).orEmpty())
        }
    }
}
