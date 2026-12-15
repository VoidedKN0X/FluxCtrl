package com.vknxworks.fluxctrl

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.vknxworks.fluxctrl.ui.lock.AppLock

class FluxCtrlApp : Application() {
    companion object {
        /** The app (for the few places without a Context, such as link handling in text). */
        @Volatile
        var instance: FluxCtrlApp? = null
            private set
    }

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        container = AppContainer(this)
        container.notifier.channels()
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                AppLock.onForeground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
                container.onForeground(true)
            }

            override fun onStop(owner: LifecycleOwner) {
                AppLock.onBackground(container.vault.enabled, container.settings.settings.value.lockTimeout.millis)
                container.onForeground(false)
            }
        })
        container.applyBackground()
    }
}
