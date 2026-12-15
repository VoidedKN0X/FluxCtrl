package com.vknxworks.fluxctrl.call

import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.notify.Notifier

/**
 * Keeps a call going while the call screen isn't in front (or the screen is off): Android only lets an app use the
 * microphone in the background from a foreground service of the microphone type. Runs only during a call, after you
 * allowed the microphone; stops when the call ends.
 */
class CallService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val c = container
        val a = c.calls.active.value
        if (a == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        runCatching { startForeground(Notifier.CALL_ID, c.notifier.ongoingCall(a.title), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) }
            .onFailure { stopSelf() }
        return START_NOT_STICKY
    }
}
