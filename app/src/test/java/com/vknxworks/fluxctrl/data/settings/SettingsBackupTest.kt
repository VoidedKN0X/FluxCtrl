package com.vknxworks.fluxctrl.data.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** The settings file, compatible both ways with FluxCtrl for Linux's backup.rs. */
class SettingsBackupTest {
    @Test
    fun roundTripAndStricterOnly() {
        val s = AppSettings(enterSends = true, loadMedia = LoadMedia.WIFI, compact = true, lockTimeout = LockTimeout.MINUTES_5, hideRecents = true, linuxTheme = "black", ring = false, sendTyping = false, recentEmoji = listOf("👍", "<:blob:9>"))
        val text = SettingsBackups.export(SettingsBackups.from(s, wallpaperColour = false, reduceTransparency = true, server = "https://chat.example.org", now = "2026-01-02T10:00:00+01:00"))
        assertTrue(text.contains("\"app\": \"FluxCtrl\""))
        assertTrue(text.contains("\"format\": 1"))
        assertTrue(text.contains("\"lock_timeout\": 300"))
        assertTrue(text.contains("\"auto_images\": true"))
        assertTrue(text.contains("\"ntfy_topic\": \"\""))
        val b = SettingsBackups.parse(text)
        assertEquals(false, b.wallpaperColour)
        assertEquals(true, b.reduceTransparency)
        assertEquals("https://chat.example.org", b.server)
        val cur = AppSettings(lockTimeout = LockTimeout.MINUTE_1, notificationText = false)
        val back = SettingsBackups.apply(b, cur, signedIn = false)
        assertTrue(back.enterSends)
        assertEquals(LoadMedia.WIFI, back.loadMedia)
        assertTrue(back.compact)
        assertFalse(back.ring)
        assertFalse(back.sendTyping)
        assertEquals(listOf("👍", "<:blob:9>"), back.recentEmoji)
        assertEquals("black", back.linuxTheme)
        assertEquals("https://chat.example.org", back.lastServer)
        // A file never makes "Lock again" wait longer, never shows message text again, never turns hiding off.
        assertEquals(LockTimeout.MINUTE_1, back.lockTimeout)
        assertFalse(back.notificationText)
        assertTrue(back.hideRecents)
        assertEquals(LockTimeout.IMMEDIATELY, SettingsBackups.apply(SettingsBackup(lockTimeout = 0), cur, true).lockTimeout)
        // Signed in: the server isn't touched.
        assertEquals("", SettingsBackups.apply(b, AppSettings(), signedIn = true).lastServer)
    }

    /** A file saved by FluxCtrl for Linux (backup::export) restores here. */
    @Test
    fun linuxFileRestores() {
        val linux = """
            {
              "app": "FluxCtrl",
              "format": 1,
              "created_at": "2026-12-14T20:00:00Z",
              "settings": {
                "theme": "dark", "wallpaper_colour": true, "reduce_transparency": false, "lock_timeout": -1,
                "notifications": true, "previews": false, "run_in_background": false, "background": true, "push": true,
                "ntfy_server": "https://ntfy.example.org", "ntfy_topic": "secret", "ring": true, "send_typing": false,
                "embeds": false, "auto_images": false, "reveal_spoilers": true, "enter_sends": true, "clock_24h": false,
                "recent_emoji": ["🎉"]
              },
              "server": "https://fluxer.com"
            }
        """.trimIndent()
        val b = SettingsBackups.parse(linux)
        val s = SettingsBackups.apply(b, AppSettings(lockTimeout = LockTimeout.HOUR_1), signedIn = false)
        assertFalse(s.notificationText)
        assertFalse(s.background)
        assertFalse(s.sendTyping)
        assertFalse(s.embeds)
        assertEquals(LoadMedia.TAP, s.loadMedia)
        assertTrue(s.revealSpoilers)
        assertTrue(s.enterSends)
        assertFalse(s.clock24h)
        assertEquals("dark", s.linuxTheme)
        assertEquals("https://ntfy.example.org", s.linuxNtfyServer)
        assertEquals(listOf("🎉"), s.recentEmoji)
        // -1 ("only after a restart") is less strict than an hour: the hour stays.
        assertEquals(LockTimeout.HOUR_1, s.lockTimeout)
        // auto_images true doesn't undo "not on mobile data".
        assertEquals(LoadMedia.WIFI, SettingsBackups.apply(SettingsBackup(autoImages = true), AppSettings(loadMedia = LoadMedia.WIFI), true).loadMedia)
    }

    /** What Android writes, FluxCtrl for Linux reads: every Linux field is there, push off, no topic. */
    @Test
    fun exportHasEveryLinuxField() {
        val text = SettingsBackups.export(SettingsBackups.from(AppSettings(), true, false, null, "x"))
        for (k in listOf("theme", "wallpaper_colour", "reduce_transparency", "lock_timeout", "notifications", "previews", "run_in_background", "background", "push", "ntfy_server", "ntfy_topic", "ring", "send_typing", "embeds", "auto_images", "reveal_spoilers", "enter_sends", "clock_24h", "recent_emoji")) {
            assertTrue(k, text.contains("\"$k\""))
        }
        assertTrue(text.contains("\"push\": false"))
        assertNull(SettingsBackups.parse(text).server)
    }

    @Test
    fun notOurs() {
        for (bad in listOf("{}", "[]", "not json", """{"app":"CordCtrl","format":1,"settings":{}}""", """{"app":"FluxCtrl","settings":{}}""")) {
            try {
                SettingsBackups.parse(bad)
                fail(bad)
            } catch (e: BackupFormatException) {
                assertFalse(e.newer)
            }
        }
        try {
            SettingsBackups.parse("""{"app":"FluxCtrl","format":2,"settings":{}}""")
            fail()
        } catch (e: BackupFormatException) {
            assertTrue(e.newer)
        }
    }
}
