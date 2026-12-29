package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A message whose sending wasn't answered: gone when it did arrive, there while it didn't. */
class PendingTest {
    private val now = 1_790_000_000_000L
    private val store = Store().apply { me = User(id = 7) }
    private fun pending(text: String, at: Long = now) = store.addPending(Message(channelId = 1, author = store.me, content = text, nonce = JsonPrimitive(Snowflake.fromTimeMs(at).toString())))
    private fun arrived(text: String, at: Long, by: Long = 7, nonce: String? = null) = Message(id = Snowflake.fromTimeMs(at) + 1, channelId = 1, author = User(id = by), content = text, nonce = nonce?.let(::JsonPrimitive))
    private fun load(vararg m: Message, older: Boolean = false) = store.addMessages(1, m.toList(), latest = !older, older = older, requested = 50)
    private val shown get() = store.messages[1]!!.list.map { (if (it.id == 0L) "waiting " else "") + it.content }

    @Test fun itGoesWhenTheHistoryHasIt() {
        pending("hello")
        load(arrived("hello", now + 500))
        assertEquals(listOf("hello"), shown)
    }

    @Test fun itGoesByItsNonce() {
        pending("hello")
        load(arrived("changed by the server", now + 500, nonce = Snowflake.fromTimeMs(now).toString()))
        assertEquals(listOf("changed by the server"), shown)
    }

    @Test fun itStaysWhenItDidNotArrive() {
        pending("hello")
        load(arrived("hello", now - 3_600_000), arrived("hello", now + 500, by = 8), arrived("other", now + 900))
        assertEquals(listOf("hello", "hello", "other", "waiting hello"), shown)
    }

    @Test fun oneOfTwoTheSame() {
        pending("ok"); pending("ok", now + 2_000)
        load(arrived("ok", now + 500))
        assertEquals(listOf("ok", "waiting ok"), shown)
    }

    @Test fun olderMessagesGoAboveIt() {
        load(arrived("b", now - 1_000)); pending("hello"); pending("again")
        load(arrived("a", now - 90_000), older = true)
        assertEquals(listOf("a", "b", "waiting hello", "waiting again"), shown)
    }

    private fun nonce(at: Long = now) = Snowflake.fromTimeMs(at).toString()
    private val out = Unsent("hello", ReplyTo(5, 1, null, true), listOf(Upload("a.txt", byteArrayOf(1, 2), spoiler = true)), silent = true, error = ApiError.NoAnswer())
    private fun event(m: String) = Json.parseToJsonElement(m)
    private fun created(nonce: String) = event("""{"id":"${Snowflake.fromTimeMs(now) + 1}","channel_id":"1","author":{"id":"7","username":"you"},"content":"hello","nonce":"$nonce"}""")

    @Test fun oneThatDidNotGoIsKeptWhole() {
        pending("hello")
        assertTrue(store.keepUnsent(1, nonce(), out))
        assertEquals(out, store.unsent[nonce()])
        load(arrived("other", now + 900))
        assertEquals(listOf("other", "waiting hello"), shown)
        assertEquals(out, store.unsent[nonce()])
        assertTrue(store.removePending(1, nonce()))
        assertTrue(store.unsent.isEmpty())
        assertEquals(listOf("other"), shown)
    }

    @Test fun oneThatArrivedIsNotKept() {
        pending("hello")
        store.apply("MESSAGE_CREATE", created(nonce()))
        assertFalse("the failure comes after the message", store.keepUnsent(1, nonce(), out))
        assertTrue(store.unsent.isEmpty())
    }

    @Test fun itIsForgottenWhenItArrivesAfterAll() {
        // By its nonce, also while an older part of the chat is shown.
        load(); store.messages[1]!!.atLatest = false
        pending("hello"); store.keepUnsent(1, nonce(), out)
        store.apply("MESSAGE_CREATE", created(nonce()))
        assertTrue(shown.isEmpty() && store.unsent.isEmpty())
        // By its text in the history.
        pending("hello"); store.keepUnsent(1, nonce(), out)
        load(arrived("hello", now + 500))
        assertEquals(listOf("hello"), shown)
        assertTrue(store.unsent.isEmpty())
    }

    @Test fun neitherTheBackgroundNorANewConnectionLosesIt() {
        load(arrived("other", now - 900)); pending("hello"); store.keepUnsent(1, nonce(), out)
        store.trimMessages(listOf(1))
        assertEquals(listOf("other", "waiting hello"), shown)
        store.trimMessages(emptyList())
        assertEquals(listOf("waiting hello"), shown)
        assertFalse("the rest has to be fetched again", store.messages[1]!!.loaded)
        store.apply("READY", event("""{"user":{"id":"7","username":"you"}}"""))
        assertEquals(listOf("waiting hello"), shown)
        assertEquals(out, store.unsent[nonce()])
    }

    @Test fun anotherAccountOrAChannelThatIsGoneTakesItAway() {
        pending("hello"); store.keepUnsent(1, nonce(), out)
        store.apply("CHANNEL_DELETE", event("""{"id":"1"}"""))
        assertTrue(store.unsent.isEmpty())
        pending("hello"); store.keepUnsent(1, nonce(), out)
        store.apply("READY", event("""{"user":{"id":"8","username":"other"}}"""))
        assertTrue(store.unsent.isEmpty() && store.messages.isEmpty())
    }

    @Test fun oneThatWasSurelyNotSentStaysWhenTheSameIsWrittenAnew() {
        pending("ok"); store.keepUnsent(1, nonce(), Unsent("ok", files = out.files, error = ApiError.Network("no route")))
        load(arrived("ok", now + 60_000))
        assertEquals(listOf("ok", "waiting ok"), shown)
        assertEquals(1, store.unsent.size)
        load(arrived("ok", now + 60_000), arrived("ok", now + 500, nonce = nonce()))
        assertTrue("its nonce always counts", shown.none { it.startsWith("waiting") } && store.unsent.isEmpty())
    }

    @Test fun oneWithOnlyAFileIsNotTakenForAnotherPicture() {
        pending(""); store.keepUnsent(1, nonce(), Unsent("", files = out.files, error = ApiError.NoAnswer()))
        load(arrived("", now + 500))
        assertEquals(listOf("", "waiting "), shown)
        assertEquals(1, store.unsent.size)
    }
}
