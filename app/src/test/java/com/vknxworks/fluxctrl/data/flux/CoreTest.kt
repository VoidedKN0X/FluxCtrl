package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

/** FluxCtrl for Linux's api, altcha and emoji test vectors, and the model, settings, permissions and Gateway payloads. */
class CoreTest {
    private fun j(s: String): JsonElement = PlainJson.parseToJsonElement(s)

    @Test
    fun snowflakeTimes() {
        // A snowflake from the shared 2015 epoch: 175928847299117063 was made 2016-04-30 11:18:25.796 UTC.
        assertEquals(1462015105796L, Snowflake.timeMs(175928847299117063L))
        assertEquals(1462015105796L, Snowflake.timeMs(Snowflake.fromTimeMs(1462015105796L)))
        assertTrue(Snowflake.nonce().toLong() > 175928847299117063L)
    }

    @Test
    fun idsFromStringsAndNumbers() {
        val c = decode<Channel>(j("""{"id":"12","type":1,"guild_id":null,"recipient_ids":["1",2],"position":3}"""))!!
        assertEquals(12L, c.id)
        assertNull(c.guildId)
        assertEquals(listOf(1L, 2L), c.recipientIds)
        assertEquals(1, c.kind)
        val r = decode<Role>(j("""{"id":"5","permissions":"9223372036854775807"}"""))!!
        assertEquals(Long.MAX_VALUE, r.permissions)
    }

    @Test
    fun times() {
        assertEquals(0L, parseTimeMs("1970-01-01T00:00:00+00:00"))
        assertEquals(1462015105796L, parseTimeMs("2016-04-30T11:18:25.796000+00:00"))
        assertEquals(1462015105796L, parseTimeMs("2016-04-30T13:18:25.796+02:00"))
        assertNull(parseTimeMs("nonsense"))
    }

    @Test
    fun lenientMessage() {
        val m = Message.parse(j("""{"id":"5","channel_id":"6","author":{"id":"7","username":"alex","global_name":null},"content":"hi","type":0,"nonce":123,"unknown_field":[1,2],"pinned":null}"""))!!
        assertEquals("alex", m.author.displayName())
        assertEquals("123", m.nonceStr())
        assertTrue(m.isRegular())
        // Written back and read again, it's the same message.
        val again = Message.parse(DJson.encodeToJsonElement(Message.serializer(), m).jsonObject)!!
        assertEquals(m, again)
        assertEquals("6", DJson.encodeToJsonElement(Message.serializer(), m).jsonObject["channel_id"].str())
    }

    @Test
    fun emojiForms() {
        val e = Emoji(9, "blob", animated = true)
        assertEquals("blob:9", e.apiName())
        assertEquals("<a:blob:9>", e.messageForm())
        assertEquals("👍", Emoji(name = "👍").apiName())
    }

    @Test
    fun userSettings() {
        val v = j("""{"status":"dnd","custom_status":{"text":"Out walking","emoji_name":"🌲","expires_at":null},"guild_folders":[{"id":77,"name":"Games","color":5793266,"guild_ids":["1","2"]},{"id":null,"guild_ids":["3"]}]}""")
        val s = UserSettings.parse(v)
        assertEquals("dnd", s.status)
        assertEquals("Out walking", s.customStatus?.text)
        assertEquals(listOf(1L, 2L), s.folders[0].guildIds)
        assertEquals("Games", s.folders[0].name)
        // A partial update keeps what it leaves out.
        val s2 = UserSettings.parse(j("""{"status":"idle"}"""), s)
        assertEquals("idle", s2.status)
        assertEquals("Out walking", s2.customStatus?.text)
        assertEquals(2, s2.folders.size)
        // Guild positions when there are no folders.
        assertEquals(listOf(listOf(5L), listOf(4L)), UserSettings.parse(j("""{"guild_positions":["5","4"]}""")).folders.map { it.guildIds })
        val cs = UserSettings.CustomStatus("hi", 0, "", 0).toJson()
        assertEquals("""{"text":"hi"}""", cs.toString())
    }

    @Test
    fun altchaSolvesItsOwnChallenge() {
        // The vector of FluxCtrl for Linux's altcha.rs test: counter 37, a 2-byte prefix, cost 100.
        val nonce = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
        val salt = ByteArray(16) { 9 }
        val key = Altcha.derive(nonce, 37, salt, 100, 32)
        val prefix = Altcha.toHex(key.copyOf(2))
        val ch = j("""{"parameters":{"algorithm":"PBKDF2/SHA-256","nonce":"${Altcha.toHex(nonce)}","salt":"${Altcha.toHex(salt)}","cost":100,"keyLength":32,"keyPrefix":"$prefix"},"signature":"ab"}""")
        val tok = Altcha.solve(ch, threads = 2)!!
        val v = j(String(Base64.getDecoder().decode(tok)))
        val c = v["solution"]["counter"].long()!!
        assertTrue(Altcha.matches(Altcha.derive(nonce, c, salt, 100, 32), prefix))
        assertEquals("ab", v["challenge"]["signature"].str())
        assertEquals(Altcha.toHex(Altcha.derive(nonce, c, salt, 100, 32)), v["solution"]["derivedKey"].str())
        // PBKDF2 against the JDK's own (RFC 6070-style check).
        val jdk = javax.crypto.SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(javax.crypto.spec.PBEKeySpec("passwordPASSWORDpassword".toCharArray(), "saltSALTsaltSALTsaltSALTsaltSALTsalt".toByteArray(), 4096, 320)).encoded
        val nonceBytes = "passwordPASSWORDpass".toByteArray()
        // derive() appends the 4-byte counter "word" (0x776f7264) to the nonce: the same password as above.
        assertArrayEquals(jdk, Altcha.derive(nonceBytes, 0x776f7264L, "saltSALTsaltSALTsaltSALTsaltSALTsalt".toByteArray(), 4096, 40))
        // Not ALTCHA's algorithm: nothing to solve.
        assertNull(Altcha.solve(j("""{"parameters":{"algorithm":"SHA-1"}}""")))
    }

    @Test
    fun instanceDiscovery() {
        assertEquals("https://fluxer.com", Instance.normalise("fluxer.com"))
        assertEquals("http://127.0.0.1:18480", Instance.normalise("http://127.0.0.1:18480/"))
        assertEquals("https://chat.example.org", Instance.normalise("https://chat.example.org/app/x"))
        val wk = j("""{"endpoints":{"api":"https://api.example.org/","api_public":"https://api.example.org","gateway":"wss://gw.example.org","media":"https://media.example.org","invite":"https://ex.gg","webapp":"https://web.example.org"},
            "features":{"account_identity":"username","voice_enabled":true},"limits":{"rules":[{"id":"default","overrides":{"max_message_length":4000}}]},"registration":{"mode":"closed"},"app_public":{"branding":{"product_name":"Example"}}}""")
        val i = Instance.parse("https://example.org", wk)!!
        assertEquals("https://api.example.org", i.api)
        assertEquals("wss://gw.example.org", i.gateway)
        assertEquals("username", i.accountIdentity)
        assertTrue(i.voice)
        assertEquals(4000, i.maxMessageLength)
        assertEquals("Example", i.name)
        assertEquals("example.org", i.host)
        assertNull(Instance.parse("https://x", j("""{"endpoints":{}}""")))
    }

    private fun role(id: Long, perms: Long) = Role(id = id, permissions = perms)

    @Test
    fun overwritesInOrder() {
        val g = 100L
        val roles = listOf(role(g, Perms.VIEW_CHANNEL or Perms.SEND_MESSAGES), role(1, Perms.ATTACH_FILES), role(2, 0))
        val b = Perms.base(g, 9, 5, listOf(1), roles)
        assertEquals(Perms.VIEW_CHANNEL or Perms.SEND_MESSAGES or Perms.ATTACH_FILES, b)
        val ow = listOf(Overwrite(g, 0, 0, Perms.VIEW_CHANNEL), Overwrite(1, 0, Perms.VIEW_CHANNEL, 0))
        assertTrue(Perms.channel(b, g, 5, listOf(1), ow) and Perms.VIEW_CHANNEL != 0L)
        assertEquals(0L, Perms.channel(b, g, 5, emptyList(), ow))
        val ow2 = listOf(Overwrite(5, 1, 0, Perms.SEND_MESSAGES))
        assertEquals(0L, Perms.channel(b, g, 5, listOf(1), ow2) and Perms.SEND_MESSAGES)
    }

    @Test
    fun ownerAndAdmin() {
        val g = 100L
        val roles = listOf(role(g, 0), role(3, Perms.ADMINISTRATOR))
        assertEquals(Perms.ALL, Perms.base(g, 5, 5, emptyList(), roles))
        assertEquals(Perms.ALL, Perms.base(g, null, 5, listOf(3), roles))
        assertEquals(Perms.ALL, Perms.channel(Perms.ALL, g, 5, listOf(3), listOf(Overwrite(g, 0, 0, Perms.VIEW_CHANNEL))))
        assertEquals(Perms.VIEW_CHANNEL, Perms.timedOut(Perms.VIEW_CHANNEL or Perms.SEND_MESSAGES))
    }

    @Test
    fun urls() {
        val i = Instance(media = "https://media.example.org")
        assertNull(avatarUrl(i, User(5, "alex"), 64))
        assertEquals("https://media.example.org/avatars/5/abc.png?size=64&animated=false", avatarUrl(i, User(5, "alex", avatar = "abc"), 64))
        assertEquals("%F0%9F%91%8D", enc("👍"))
        assertEquals("blob%3A12", enc("blob:12"))
        assertEquals("https://media.example.org/attachments/1/2/a.webp?ex=1&width=400&format=png", previewUrl("https://media.example.org/attachments/1/2/a.webp?ex=1", 400, 300))
        assertEquals("https://m/a.JPG?width=10&format=jpeg", previewUrl("https://m/a.JPG", 10, 10))
    }

    @Test
    fun gatewayPayloads() {
        val s = Gateway.subscriptions(9, 11, 2)
        assertEquals("[[0,99],[100,199]]", s["subscriptions"]["9"]["member_list_channels"]["11"].toString())
        assertEquals(true, s["subscriptions"]["9"]["typing"].bool())
        assertEquals("9", Gateway.requestMemberIds(9, listOf(1)).get("guild_id").str())
        assertEquals("""{"status":"idle","afk":false,"mobile":true}""", Gateway.presence("idle", null).toString())
        val v = Gateway.voiceState(null, 4, "c1", mute = true, video = false, p2p = false)
        assertEquals("4", v["channel_id"].str())
        assertEquals("c1", v["connection_id"].str())
        assertEquals(false, v["p2p"].bool())
        assertTrue(Gateway.voiceState(3, null, null, false, false, null)["channel_id"] is kotlinx.serialization.json.JsonNull)
    }

    @Test
    fun emojiShortcodes() {
        val t = EmojiTable.load(java.io.File("src/main/assets/emoji.tsv").inputStream())
        assertTrue(t.all.size > 1500)
        assertEquals("👍", t.byName("+1"))
        assertEquals("hi 👍 :nope: there", t.replaceShortcodes("hi :+1: :nope: there"))
        assertEquals("grinning", t.nameOf("😀"))
        assertEquals("😀", t.search("grinning", 3).first().ch)
        // FluxCtrl for Linux's emoji names vector.
        assertEquals("👍", t.byName("thumbsup"))
    }
}
