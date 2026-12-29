package com.vknxworks.fluxctrl.ui.chat

import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A change to a message that couldn't be saved isn't lost, whatever is in the field by then. */
class FailedEditTest {
    private fun changed(t: String) = TextFieldValue(t)

    @Test fun comesBackAtOnceWhenTheFieldIsFree() {
        val st = ComposerState(1)
        assertTrue(st.takeBack(7, changed("better"), listOf("@Alex" to "<@3>")))
        assertEquals(7L, st.editing)
        assertEquals("better", st.text.text)
        assertEquals(listOf("@Alex" to "<@3>"), st.tokens.toList())
    }

    @Test fun waitsWhileSomethingElseIsWritten() {
        val st = ComposerState(1)
        st.text = changed("something new")
        assertFalse(st.takeBack(7, changed("better"), emptyList()))
        assertEquals("something new", st.text.text)
        assertNull(st.editing)
        // Sent: the field is empty.
        st.text = changed("")
        assertTrue(st.nextChange())
        assertEquals(7L, st.editing)
        assertEquals("better", st.text.text)
        assertFalse(st.nextChange())
    }

    @Test fun everyOneComesBackAndTheLastTryOfOneCounts() {
        val st = ComposerState(1)
        st.text = changed("x")
        st.takeBack(7, changed("seven"), emptyList())
        st.takeBack(8, changed("eight"), emptyList())
        st.takeBack(7, changed("seven again"), emptyList())
        st.text = changed("")
        assertTrue(st.nextChange())
        assertEquals("eight", st.text.text)
        st.cancel()
        assertEquals(7L, st.editing)
        assertEquals("seven again", st.text.text)
        st.cancel()
        assertNull(st.editing)
        assertEquals("", st.text.text)
    }
}
