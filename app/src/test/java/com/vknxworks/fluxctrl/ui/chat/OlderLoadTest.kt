package com.vknxworks.fluxctrl.ui.chat

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelChildren
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OlderLoadTest {
    private val job = SupervisorJob()
    private val older = OlderLoad(CoroutineScope(job + Dispatchers.Unconfined + CoroutineExceptionHandler { _, _ -> }))
    private val shown = mutableListOf<String>()

    @Test fun `a second load while the first one runs isn't started, and the first one's messages arrive`() {
        val answer = CompletableDeferred<String>()
        older.start { shown += answer.await() }
        older.start { shown += "second" }
        assertTrue(older.running)
        answer.complete("first")
        assertEquals(listOf("first"), shown)
        assertFalse(older.running)
    }

    @Test fun `after a load the next one starts`() {
        older.start { shown += "first" }
        older.start { shown += "second" }
        assertEquals(listOf("first", "second"), shown)
        assertFalse(older.running)
    }

    @Test fun `after a load that was called off or failed the next one can start`() {
        older.start { CompletableDeferred<Unit>().await(); shown += "called off" }
        job.cancelChildren()
        assertFalse(older.running)
        older.start { error("no connection") }
        assertFalse(older.running)
        older.start { shown += "next" }
        assertEquals(listOf("next"), shown)
    }
}
