package com.vknxworks.fluxctrl.data.flux

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Base64

/** FluxCtrl for Linux's webpush.rs test: RFC 8291 section 5's example, decrypted with its receiver key. */
class WebPushTest {
    private fun d(s: String) = Base64.getUrlDecoder().decode(s)

    @Test
    fun rfc8291Example() {
        val pub = d("BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4")
        val keys = WebPushKeys(WebPushKeys.privateKey(d("q1dXpw3UpT5VOmu_cf_v6ih07Aems3njxI-JWgLcM94")), pub, d("BTBZMqHH6r4Tts7J_aSIgg"))
        val body = d("DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN")
        assertEquals("When I grow up, I want to be a watermelon", String(WebPush.decrypt(keys, body)!!))
        // Another key can't open it, nor a broken record.
        assertNull(WebPush.decrypt(WebPushKeys.generate(), body))
        assertNull(WebPush.decrypt(keys, body.copyOf(40)))
        // Stored and read back.
        val again = WebPushKeys.fromSecret(keys.toSecret())!!
        assertArrayEquals(pub, again.public)
        assertEquals("When I grow up, I want to be a watermelon", String(WebPush.decrypt(again, body)!!))
    }

    @Test
    fun generatedKeysAndPayloads() {
        val k = WebPushKeys.generate()
        assertEquals(65, k.public.size)
        assertEquals(k.publicB64(), WebPushKeys.fromSecret(k.toSecret())!!.publicB64())
        assertEquals(WebPush.Push.Clear(5), WebPush.parse("""{"type":"notification_clear","data":{"channel_id":"5"}}""".toByteArray()))
        assertEquals(WebPush.Push.Ring(6, "Alex"), WebPush.parse("""{"data":{"type":"call_ring","channel_id":"6","caller_name":"Alex"}}""".toByteArray()))
        assertEquals(WebPush.Push.Message(7, "Sam", "hi"), WebPush.parse("""{"title":"Sam","body":"hi","data":{"channel_id":"7"}}""".toByteArray()))
        assertEquals(WebPush.Push.Other, WebPush.parse("nonsense".toByteArray()))
    }
}
