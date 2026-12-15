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
