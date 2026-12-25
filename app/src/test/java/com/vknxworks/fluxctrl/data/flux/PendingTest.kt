package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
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
}
