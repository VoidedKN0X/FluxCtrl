package com.vknxworks.fluxctrl.ui.signin

import org.junit.Assert.assertEquals
import org.junit.Test

class ServerFieldTest {
    @Test
    fun `the server used last shows as soon as the settings are read`() {
        assertEquals("fluxer.com", serverField(null, ""))
        assertEquals("chat.example.org", serverField(null, "https://chat.example.org"))
        assertEquals("http://192.168.0.10:8080", serverField(null, "http://192.168.0.10:8080"))
    }

    @Test
    fun `what was typed stays when the settings come in later`() {
        assertEquals("other.example.org", serverField("other.example.org", ""))
        assertEquals("other.example.org", serverField("other.example.org", "https://chat.example.org"))
        assertEquals("", serverField("", "https://chat.example.org"))
    }
}
