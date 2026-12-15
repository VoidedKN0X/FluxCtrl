package com.vknxworks.fluxctrl.data.settings

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/**
 * A FluxCtrl settings file, the same format as FluxCtrl for Linux's backup (`{"app":"FluxCtrl","format":1,
 * "created_at":…,"settings":{…},"server":…}`, its settings.json fields in snake_case), so a file from either restores
 * on the other. Never the sign-in, push keys, PIN or messages. Every field is optional, so files from older or newer
 * versions restore what they can. Privacy settings only get stricter.
 */
data class SettingsBackup(
    val format: Int = FORMAT,
    val createdAt: String? = null,
    val notifications: Boolean? = null,
    /** Linux: previews. Restoring can only turn this off, never on. */
    val notificationText: Boolean? = null,
    /** Linux: run_in_background. */
    val background: Boolean? = null,
    val ring: Boolean? = null,
    val sendTyping: Boolean? = null,
    val enterSends: Boolean? = null,
    val embeds: Boolean? = null,
    /** Linux: auto_images. */
    val autoImages: Boolean? = null,
    /** Android only: always, wifi or tap. */
    val loadMedia: String? = null,
    val autoplayGifs: Boolean? = null,
    val revealSpoilers: Boolean? = null,
    val clock24h: Boolean? = null,
    val compact: Boolean? = null,
    val recentEmoji: List<String>? = null,
    val theme: String? = null,
    val wallpaperColour: Boolean? = null,
    val reduceTransparency: Boolean? = null,
    val ntfyServer: String? = null,
    /** Seconds (Linux: 0, 60, 300, 900, 3600, -1 for "after a restart"). Restoring can only make it sooner. */
    val lockTimeout: Long? = null,
    /** Restoring can only turn these on, never off. */
    val hideScreenshots: Boolean? = null,
    val hideRecents: Boolean? = null,
    /** The server you sign in to (offered on the sign-in screen when signed out). */
    val server: String? = null,
) {
    companion object {
        const val APP = "FluxCtrl"
        const val FORMAT = 1
    }
}

class BackupFormatException(val newer: Boolean) : Exception()

/** Linux's lock seconds ↔ the Android choices. */
fun LockTimeout.seconds(): Long = if (millis < 0) -1 else millis / 1000
fun lockFromSeconds(s: Long): LockTimeout? = LockTimeout.entries.firstOrNull { it.seconds() == s }

object SettingsBackups {
    const val MAX_BYTES = 512 * 1024

    private val json = Json { prettyPrint = true }

    fun from(s: AppSettings, wallpaperColour: Boolean, reduceTransparency: Boolean, server: String?, now: String) = SettingsBackup(
        createdAt = now,
        notifications = s.notifications,
        notificationText = s.notificationText,
        background = s.background,
        ring = s.ring,
        sendTyping = s.sendTyping,
        enterSends = s.enterSends,
        embeds = s.embeds,
        autoImages = s.loadMedia != LoadMedia.TAP,
        loadMedia = s.loadMedia.key,
        autoplayGifs = s.autoplayGifs,
        revealSpoilers = s.revealSpoilers,
        clock24h = s.clock24h,
        compact = s.compact,
        recentEmoji = s.recentEmoji,
        theme = s.linuxTheme,
        wallpaperColour = wallpaperColour,
        reduceTransparency = reduceTransparency,
        ntfyServer = s.linuxNtfyServer,
        lockTimeout = s.lockTimeout.seconds(),
        hideScreenshots = s.hideScreenshots,
        hideRecents = s.hideRecents,
        server = server?.takeIf { it.isNotEmpty() },
    )

    /** The file's text; the settings object has every field FluxCtrl for Linux's Settings has. */
    fun export(b: SettingsBackup): String {
        val o = buildJsonObject {
            put("app", SettingsBackup.APP)
            put("format", b.format)
            put("created_at", b.createdAt ?: "")
            put(
                "settings",
                buildJsonObject {
                    put("theme", b.theme ?: "system")
                    put("wallpaper_colour", b.wallpaperColour ?: true)
                    put("reduce_transparency", b.reduceTransparency ?: false)
                    put("lock_timeout", b.lockTimeout ?: 0)
                    put("notifications", b.notifications ?: true)
                    put("previews", b.notificationText ?: true)
                    put("run_in_background", b.background ?: true)
                    put("background", b.background ?: true)
                    // Push through ntfy is Linux's: off, and the topic belongs to that phone's registration.
                    put("push", false)
                    put("ntfy_server", b.ntfyServer ?: "https://ntfy.sh")
                    put("ntfy_topic", "")
                    put("ring", b.ring ?: true)
                    put("send_typing", b.sendTyping ?: true)
                    put("embeds", b.embeds ?: true)
                    put("auto_images", b.autoImages ?: true)
                    put("reveal_spoilers", b.revealSpoilers ?: false)
                    put("enter_sends", b.enterSends ?: false)
                    put("clock_24h", b.clock24h ?: true)
                    putJsonArray("recent_emoji") { b.recentEmoji.orEmpty().forEach { add(JsonPrimitive(it)) } }
                    // Android's own (FluxCtrl for Linux leaves them alone).
                    b.loadMedia?.let { put("load_media", it) }
                    b.autoplayGifs?.let { put("autoplay_gifs", it) }
                    b.compact?.let { put("compact", it) }
                    b.hideScreenshots?.let { put("hide_screenshots", it) }
                    b.hideRecents?.let { put("hide_recents", it) }
                },
            )
            b.server?.let { put("server", it) }
        }
        return json.encodeToString(JsonElement.serializer(), o)
    }

    fun parse(text: String): SettingsBackup {
        val root = runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull() ?: throw BackupFormatException(newer = false)
        // The app has to be named in the file itself (a missing field isn't filled in with a default).
        if ((root["app"] as? JsonPrimitive)?.contentOrNull != SettingsBackup.APP) throw BackupFormatException(newer = false)
        val format = (root["format"] as? JsonPrimitive)?.intOrNull ?: (root["version"] as? JsonPrimitive)?.intOrNull ?: throw BackupFormatException(newer = false)
        if (format > SettingsBackup.FORMAT) throw BackupFormatException(newer = true)
        val s = root["settings"] as? JsonObject ?: JsonObject(emptyMap())
        fun prim(k: String) = s[k] as? JsonPrimitive
        fun str(k: String) = prim(k)?.takeIf { it.isString }?.contentOrNull
        fun bool(k: String) = prim(k)?.booleanOrNull
        return SettingsBackup(
            format = format,
            createdAt = (root["created_at"] as? JsonPrimitive)?.contentOrNull,
            notifications = bool("notifications"),
            notificationText = bool("previews"),
            background = bool("run_in_background") ?: bool("background"),
            ring = bool("ring"),
            sendTyping = bool("send_typing"),
            enterSends = bool("enter_sends"),
            embeds = bool("embeds"),
            autoImages = bool("auto_images"),
            loadMedia = str("load_media"),
            autoplayGifs = bool("autoplay_gifs"),
            revealSpoilers = bool("reveal_spoilers"),
            clock24h = bool("clock_24h"),
            compact = bool("compact"),
            recentEmoji = (s["recent_emoji"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull },
            theme = str("theme"),
            wallpaperColour = bool("wallpaper_colour"),
            reduceTransparency = bool("reduce_transparency"),
            ntfyServer = str("ntfy_server"),
            lockTimeout = prim("lock_timeout")?.longOrNull,
            hideScreenshots = bool("hide_screenshots"),
            hideRecents = bool("hide_recents"),
            server = (root["server"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() },
        )
    }

    /**
     * [b] applied to [cur]: chat and notification settings are replaced (anything unknown stays as it is); privacy only
     * gets stricter: the file can make "Lock again" sooner, never later, turn the hide switches on, never off, and
     * hide message text in notifications, never show it again. The server is only offered when signed out.
     */
    fun apply(b: SettingsBackup, cur: AppSettings, signedIn: Boolean): AppSettings {
        val lock = b.lockTimeout?.let { lockFromSeconds(it) }
        val media = LoadMedia.entries.firstOrNull { it.key == b.loadMedia }
            ?: when (b.autoImages) {
                false -> LoadMedia.TAP
                true -> if (cur.loadMedia == LoadMedia.TAP) LoadMedia.ALWAYS else cur.loadMedia
                null -> cur.loadMedia
            }
        return cur.copy(
            notifications = b.notifications ?: cur.notifications,
            notificationText = cur.notificationText && b.notificationText != false,
            background = b.background ?: cur.background,
            ring = b.ring ?: cur.ring,
            sendTyping = b.sendTyping ?: cur.sendTyping,
            enterSends = b.enterSends ?: cur.enterSends,
            embeds = b.embeds ?: cur.embeds,
            loadMedia = media,
            autoplayGifs = b.autoplayGifs ?: cur.autoplayGifs,
            revealSpoilers = b.revealSpoilers ?: cur.revealSpoilers,
            clock24h = b.clock24h ?: cur.clock24h,
            compact = b.compact ?: cur.compact,
            recentEmoji = b.recentEmoji?.take(24) ?: cur.recentEmoji,
            linuxTheme = b.theme?.takeIf { it in listOf("system", "light", "dark", "black") } ?: cur.linuxTheme,
            linuxNtfyServer = b.ntfyServer ?: cur.linuxNtfyServer,
            lockTimeout = if (lock != null && lock.ordinal <= cur.lockTimeout.ordinal) lock else cur.lockTimeout,
            hideScreenshots = cur.hideScreenshots || b.hideScreenshots == true,
            hideRecents = cur.hideRecents || b.hideRecents == true,
            lastServer = if (!signedIn && b.server != null) b.server else cur.lastServer,
        )
    }
}
