package com.vknxworks.fluxctrl

import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.vknxworks.fluxctrl.data.Account
import com.vknxworks.fluxctrl.data.Images
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.SignIn
import com.vknxworks.fluxctrl.data.Calls
import com.vknxworks.fluxctrl.data.crypto.DataKeyStore
import com.vknxworks.fluxctrl.data.crypto.KeystoreWrapper
import com.vknxworks.fluxctrl.data.flux.EmojiTable
import com.vknxworks.fluxctrl.data.lock.LockVault
import com.vknxworks.fluxctrl.data.settings.AppSettings
import com.vknxworks.fluxctrl.data.settings.SettingsRepository
import com.vknxworks.fluxctrl.notify.BackgroundService
import com.vknxworks.fluxctrl.notify.Notifier
import com.vknxworks.fluxctrl.ui.lock.AppLock
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Manual dependency container; one per process. */
class AppContainer(val context: Context) {
    /** Work that outlives a screen. A failure there must never close the app, so it's dropped here instead. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })
    val mainHandler = Handler(Looper.getMainLooper())

    val settings = SettingsRepository(context, appScope)

    /** The key the Fluxer sign-in is sealed with at rest. */
    private val dataKeys = DataKeyStore(context.filesDir, KeystoreWrapper("fluxctrl_data_at_rest"))
    val account = Account(context.filesDir, dataKeys, appScope, { toast(context.getString(R.string.not_saved)) })

    /** The app lock's PIN and fingerprint key (the shared Ctrl series lock). */
    val vault = LockVault(context, "fluxctrl")

    /** One HTTP client for everything (its connections and threads are shared). */
    val http: OkHttpClient = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()

    val images = Images(context, { http }, { session.value?.rest?.token }, { session.value?.rest?.instance?.api })
    val notifier = Notifier(context, this)
    val calls = Calls(this)
    val push = com.vknxworks.fluxctrl.data.Push(this, dataKeys)
    val emoji: EmojiTable by lazy { context.assets.open("emoji.tsv").use { EmojiTable.load(it) } }

    /** The signed-in session, or null. */
    val session = MutableStateFlow<Session?>(null)

    /** Short messages for you (toasts). */
    fun toast(text: String) {
        mainHandler.post { Toast.makeText(context, text, Toast.LENGTH_LONG).show() }
    }

    private var foreground = false
    private var pauseJob: Job? = null

    init {
        AppLock.onLocked = { vault.close() }
        // A saved sign-in that opens later than at the start (the phone's secure storage was busy): go on with it.
        appScope.launch {
            var shut = false
            account.unreadable.collect {
                if (it) shut = true
                else if (shut) {
                    shut = false
                    withContext(Dispatchers.Main) {
                        if (foreground) ensureSession()?.let {
                            it.resume()
                            it.check()
                            it.windowState(true)
                        }
                    }
                    applyBackground()
                }
            }
        }
        // The network came back (or changed): check the Gateway connection at once instead of waiting for the next
        // heartbeat (Linux: GNetworkMonitor).
        runCatching {
            context.getSystemService(android.net.ConnectivityManager::class.java)?.registerDefaultNetworkCallback(object : android.net.ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: android.net.Network) {
                    mainHandler.post { session.value?.check() }
                }
            })
        }
    }

    /** Starts the session when signed in and none runs yet (main thread). */
    fun ensureSession(background: Boolean = false): Session? {
        session.value?.let { return it }
        val signIn = account.current() ?: return null
        val s = Session(this, signIn, background && !foreground)
        session.value = s
        if (!foreground && !keepsRunning()) s.pause()
        appScope.launch { images.trimDisk() }
        return s
    }

    /** After a sign-in: keep the token, connect, show the tabs. */
    fun signedIn(signIn: SignIn): Boolean {
        if (!account.save(signIn)) return false
        appScope.launch { settings.remember { it.copy(lastServer = signIn.instance.origin) } }
        session.value?.stop()
        session.value = null
        ensureSession()
        applyBackground()
        return true
    }

    /** The server said the token isn't valid any more (signed out elsewhere). */
    fun onSignedOutByServer() {
        calls.leave()
        session.value = null
        notifier.withdrawAll()
        appScope.launch {
            forgetSignIn()
            applyBackground()
        }
        if (foreground) toast(context.getString(R.string.signed_out_by_server)) else notifier.signedOut()
    }

    /** The sign-in goes from this phone; when that doesn't work it comes back at the next start, so that is said. */
    private suspend fun forgetSignIn() {
        if (!account.forget()) toast(context.getString(R.string.sign_in_not_deleted))
    }

    /** Signs out: everything about the account goes from this phone, then the server ends the session. False: still signed in, nothing changed. */
    suspend fun signOut(): Boolean {
        withContext(Dispatchers.Main) {
            // On the phone first: when that doesn't work nothing has changed, and the session isn't ended behind your back.
            if (!account.forget()) {
                toast(context.getString(R.string.sign_in_not_deleted))
                return@withContext false
            }
            calls.leave()
            push.stop(forget = true)
            val old = session.value
            session.value = null
            notifier.withdrawAll()
            // Without an answer you're still signed out here.
            old?.signOut()
            true
        }.let { if (!it) return false }
        withContext(Dispatchers.IO) { images.clear() }
        applyBackground()
        return true
    }

    /**
     * The key behind the PIN can't be used any more and the fingerprint doesn't open the lock either. Unlike "Forgot
     * PIN?" everything stays: nothing is encrypted with that key. The old lock stays until [pin] is saved, so cut off
     * before that, this can be done again.
     */
    suspend fun replaceLostLock(pin: String): Unit = withContext(Dispatchers.Default) { vault.setUp(pin) }

    /**
     * "Forgot PIN?": the PIN can't be recovered, and skipping it would make the lock pointless, so the lock goes, you're
     * signed out of Fluxer on this phone and its cached pictures are deleted (as FluxCtrl for Linux does).
     */
    suspend fun forgetEverything() = withContext(NonCancellable) {
        // To the end, also when the lock screen goes meanwhile (the app is closed): the lock may only go once the
        // account behind it is gone, whatever fails in signing out.
        // [Account.forget] once more: what fails after the deletion doesn't keep the lock on.
        val gone = runCatching { signOut() }.getOrElse { withContext(Dispatchers.Main) { account.forget() } }
        if (!gone) return@withContext
        withContext(Dispatchers.Main) {
            session.value?.stop()
            session.value = null
        }
        // The settings go too, also a damaged file that was set aside. The account is gone; the rest can be done again.
        if (runCatching { settings.safe.wipe(); vault.disable() }.isFailure) {
            toast(context.getString(R.string.lock_off_failed))
            return@withContext
        }
        AppLock.markUnlocked()
    }

    suspend fun enableLock(pin: String) {
        AppLock.markUnlocked()
        withContext(Dispatchers.Default) { vault.setUp(pin) }
    }

    /** After the PIN was confirmed. Nothing is sealed with the lock here. Throws, still on, when it can't or the app locked. */
    fun disableLock() = vault.turnOff()

    fun onUnlocked() {
        AppLock.markUnlocked()
    }

    /** Whether FluxCtrl keeps its connection while you're away. */
    fun keepsRunning(s: AppSettings = settings.settings.value): Boolean =
        // Notifications (and the ringing of calls) are what the connection is kept for: with Android's notification
        // permission refused, it isn't.
        s.background && s.notifications && account.signedIn && !s.push && notifier.allowed()

    /** Whether push through UnifiedPush is wanted (instead of the background connection). */
    fun wantsPush(s: AppSettings = settings.settings.value): Boolean = s.background && s.notifications && account.signedIn && s.push

    /** Starts or stops the background service to match the settings (after the saved settings are read). */
    fun applyBackground() {
        appScope.launch {
            settings.loaded.first { it }
            val intent = Intent(context, BackgroundService::class.java)
            withContext(Dispatchers.Main) {
                val st = settings.settings.value
                if (wantsPush(st)) push.start(st.pushDistributor.ifEmpty { null }) else if (push.status.value != com.vknxworks.fluxctrl.data.Push.Status.Off) push.stop(forget = false)
                if (keepsRunning()) {
                    runCatching { context.startForegroundService(intent) }
                    session.value?.resume()
                } else {
                    runCatching { context.stopService(intent) }
                    if (!foreground) session.value?.pause()
                }
            }
        }
    }

    /** FluxCtrl came to the front (or left it). Without background mode the connection closes a minute after you leave. */
    fun onForeground(visible: Boolean) {
        foreground = visible
        pauseJob?.cancel()
        if (visible) {
            ensureSession()?.let {
                it.resume()
                it.check()
                it.windowState(true)
            }
            return
        }
        session.value?.windowState(false)
        if (!keepsRunning()) pauseJob = appScope.launch(Dispatchers.Main) {
            delay(60_000)
            if (!foreground && !keepsRunning()) session.value?.pause()
        }
    }
}

val Context.container: AppContainer
    get() = (applicationContext as FluxCtrlApp).container
