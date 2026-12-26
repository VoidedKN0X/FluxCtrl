package com.vknxworks.fluxctrl.data.settings

import android.content.Context
import androidx.annotation.StringRes
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.vknxworks.fluxctrl.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/** Only for [SettingsRepository.safe]: nothing else reads or writes it. */
private val Context.appDataStore: DataStore<Preferences> by preferencesDataStore(name = "fluxctrl")

/** How long FluxCtrl can be in the background before the app lock asks again (-1: only after a restart). */
enum class LockTimeout(@StringRes val label: Int, val millis: Long) {
    IMMEDIATELY(R.string.lock_again_immediately, 0L),
    MINUTE_1(R.string.lock_again_1m, 60_000L),
    MINUTES_5(R.string.lock_again_5m, 5 * 60_000L),
    MINUTES_15(R.string.lock_again_15m, 15 * 60_000L),
    HOUR_1(R.string.lock_again_1h, 60 * 60_000L),
    RESTART(R.string.lock_again_restart, -1L),
}

/** When pictures and previews load: always, not on metered (mobile) connections, or only when tapped. Keys as on Linux. */
enum class LoadMedia(val key: String, @StringRes val label: Int) {
    ALWAYS("always", R.string.media_always),
    WIFI("wifi", R.string.media_wifi),
    TAP("tap", R.string.media_tap),
}

/**
 * FluxCtrl's own settings: the same ones as FluxCtrl for Linux (its settings.json fields) plus the series' privacy
 * switches. Nothing secret is in here: the Fluxer sign-in is sealed separately (data/Account.kt).
 */
data class AppSettings(
    /** Notifications on this phone (your notification settings on the server decide which messages notify). */
    val notifications: Boolean = true,
    /** Show who wrote what in notifications (off: "New message"). Hidden anyway while FluxCtrl is locked. Linux: previews. */
    val notificationText: Boolean = true,
    /** "Run in the background": keep the Gateway connection (a foreground service) for notifications and calls. */
    val background: Boolean = true,
    /** With Run in the background: push through UnifiedPush (Linux: push through ntfy) instead of staying connected. */
    val push: Boolean = false,
    /** The UnifiedPush distributor chosen (package name; empty: the only one there is). */
    val pushDistributor: String = "",
    /** Incoming calls ring (direct messages and groups). */
    val ring: Boolean = true,
    /** Let others see when you're typing. */
    val sendTyping: Boolean = true,
    /** The Enter key sends (otherwise it starts a new line; the send button sends). */
    val enterSends: Boolean = false,
    /** Link previews and rich embeds under messages. */
    val embeds: Boolean = true,
    /** Pictures load by themselves (Linux: auto_images), not on mobile data, or only when tapped. */
    val loadMedia: LoadMedia = LoadMedia.ALWAYS,
    /** GIFs and animated emoji play by themselves. */
    val autoplayGifs: Boolean = true,
    /** Spoilers show right away (otherwise tap to reveal). */
    val revealSpoilers: Boolean = false,
    /** 24-hour times. */
    val clock24h: Boolean = true,
    /** Smaller message layout: no avatars, names inline. */
    val compact: Boolean = false,
    /** Recently used emoji, newest first (at most 24). */
    val recentEmoji: List<String> = emptyList(),
    /** FluxCtrl for Linux's theme choice; Android follows the phone's dark theme, but backups keep it for Linux. */
    val linuxTheme: String = "system",
    /** Linux's ntfy push server (push through ntfy is Linux-only); kept for backups. */
    val linuxNtfyServer: String = "https://ntfy.sh",
    val lockTimeout: LockTimeout = LockTimeout.IMMEDIATELY,
    /** "Hide in screenshots": FLAG_SECURE (screenshots, recordings and the Recents preview). */
    val hideScreenshots: Boolean = false,
    /** "Hide in recent apps": the Recents view shows a blank card. */
    val hideRecents: Boolean = false,
    /** The server typed last on the sign-in screen. */
    val lastServer: String = "",
    /** The tab shown last ("chats", "communities", "inbox"). */
    val lastTab: String = "chats",
)

class SettingsRepository(private val context: Context, scope: CoroutineScope) {
    private object K {
        val notifications = booleanPreferencesKey("notifications")
        val notificationText = booleanPreferencesKey("notification_text")
        val background = booleanPreferencesKey("background")
        val ring = booleanPreferencesKey("ring")
        val push = booleanPreferencesKey("push")
        val pushDistributor = stringPreferencesKey("push_distributor")
        val sendTyping = booleanPreferencesKey("send_typing")
        val enterSends = booleanPreferencesKey("enter_sends")
        val embeds = booleanPreferencesKey("embeds")
        val loadMedia = stringPreferencesKey("load_media")
        val autoplayGifs = booleanPreferencesKey("autoplay_gifs")
        val revealSpoilers = booleanPreferencesKey("reveal_spoilers")
        val clock24h = booleanPreferencesKey("clock_24h")
        val compact = booleanPreferencesKey("compact")
        val recentEmoji = stringPreferencesKey("recent_emoji")
        val linuxTheme = stringPreferencesKey("theme")
        val linuxNtfy = stringPreferencesKey("ntfy_server")
        val lockTimeout = stringPreferencesKey("lock_timeout")
        val hideScreenshots = booleanPreferencesKey("hide_screenshots")
        val hideRecents = booleanPreferencesKey("hide_recents")
        val lastServer = stringPreferencesKey("last_server")
        val lastTab = stringPreferencesKey("last_tab")
    }

    /** The saved settings; while they can't be read, the defaults with everything that hides something on. */
    val safe = SafePrefs(context.appDataStore, File(context.filesDir, "datastore/fluxctrl.preferences_pb")) {
        it[K.hideScreenshots] = true
        it[K.hideRecents] = true
        it[K.notificationText] = false
        it[K.sendTyping] = false
        it[K.loadMedia] = LoadMedia.TAP.key
    }

    private val prefs: Flow<Preferences> = safe.dataOrCautious

    private val current = MutableStateFlow(safe.cautious.toSettings())
    private val read = MutableStateFlow(false)

    /** The settings; the defaults until the saved ones have been read (see [loaded]). */
    val settings: StateFlow<AppSettings> = current

    /** True once the saved settings have been read from storage. */
    val loaded: StateFlow<Boolean> = read

    init {
        scope.launch {
            prefs.map { it.toSettings() }.collect { s ->
                current.value = s
                read.value = true
            }
        }
    }

    /** The saved settings for a settings file; null while they can't be read. See [SafePrefs.own]. */
    suspend fun ownOrNull(): AppSettings? = safe.own()?.toSettings()

    private fun Preferences.toSettings() = AppSettings(
        notifications = this[K.notifications] ?: true,
        notificationText = this[K.notificationText] ?: true,
        background = this[K.background] ?: true,
        ring = this[K.ring] ?: true,
        push = this[K.push] ?: false,
        pushDistributor = this[K.pushDistributor] ?: "",
        sendTyping = this[K.sendTyping] ?: true,
        enterSends = this[K.enterSends] ?: false,
        embeds = this[K.embeds] ?: true,
        loadMedia = LoadMedia.entries.firstOrNull { it.key == this[K.loadMedia] } ?: LoadMedia.ALWAYS,
        autoplayGifs = this[K.autoplayGifs] ?: true,
        revealSpoilers = this[K.revealSpoilers] ?: false,
        clock24h = this[K.clock24h] ?: true,
        compact = this[K.compact] ?: false,
        recentEmoji = this[K.recentEmoji]?.split('\u0000')?.filter { it.isNotEmpty() } ?: emptyList(),
        linuxTheme = this[K.linuxTheme] ?: "system",
        linuxNtfyServer = this[K.linuxNtfy] ?: "https://ntfy.sh",
        lockTimeout = enumOr(this[K.lockTimeout], LockTimeout.IMMEDIATELY),
        hideScreenshots = this[K.hideScreenshots] ?: false,
        hideRecents = this[K.hideRecents] ?: false,
        lastServer = this[K.lastServer] ?: "",
        lastTab = this[K.lastTab] ?: "chats",
    )

    /** Something the app remembers by itself (the tab shown last): while the settings can't be read, that isn't worth a word. */
    suspend fun remember(transform: (AppSettings) -> AppSettings) {
        if (!safe.unreadable.value) update(transform)
    }

    private val _notSaved = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** A change that couldn't be saved although the settings can be read: the app says so ([com.vknxworks.fluxctrl.ui.components.NotSavedNotice]). */
    val notSaved: SharedFlow<Unit> = _notSaved

    /** Saves a change. If the phone's storage fails, the change is dropped instead of closing the app, and this is false. */
    suspend fun update(transform: (AppSettings) -> AppSettings): Boolean {
        return try {
            safe.edit { p ->
                val s = transform(p.toSettings())
                p[K.notifications] = s.notifications
                p[K.notificationText] = s.notificationText
                p[K.background] = s.background
                p[K.ring] = s.ring
                p[K.push] = s.push
                p[K.pushDistributor] = s.pushDistributor
                p[K.sendTyping] = s.sendTyping
                p[K.enterSends] = s.enterSends
                p[K.embeds] = s.embeds
                p[K.loadMedia] = s.loadMedia.key
                p[K.autoplayGifs] = s.autoplayGifs
                p[K.revealSpoilers] = s.revealSpoilers
                p[K.clock24h] = s.clock24h
                p[K.compact] = s.compact
                p[K.recentEmoji] = s.recentEmoji.joinToString("\u0000")
                p[K.linuxTheme] = s.linuxTheme
                p[K.linuxNtfy] = s.linuxNtfyServer
                p[K.lockTimeout] = s.lockTimeout.name
                p[K.hideScreenshots] = s.hideScreenshots
                p[K.hideRecents] = s.hideRecents
                p[K.lastServer] = s.lastServer
                p[K.lastTab] = s.lastTab
            }
            true
        } catch (e: IOException) {
            if (!safe.unreadable.value) _notSaved.tryEmit(Unit)
            // The settings stay as they were.
            false
        }
    }

    /** Puts an emoji first in the recent list (at most 24), as on Linux. */
    suspend fun usedEmoji(e: String) = remember { s -> s.copy(recentEmoji = (listOf(e) + s.recentEmoji.filter { it != e }).take(24)) }
}

private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    name?.let { n -> enumValues<E>().firstOrNull { it.name == n } } ?: default
