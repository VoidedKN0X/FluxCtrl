package com.vknxworks.fluxctrl.data

import com.vknxworks.fluxctrl.data.crypto.DataKeyStore
import com.vknxworks.fluxctrl.data.crypto.KeyWrapper
import com.vknxworks.fluxctrl.data.crypto.SealedFile
import com.vknxworks.fluxctrl.data.flux.Instance
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.io.IOException
import java.nio.file.Files

/** The saved sign-in when the phone's secure storage works, is busy, or lost its key. */
class AccountTest {
    private class Phone : KeyWrapper {
        var busy = false
        private var now = 0
        var dead = emptySet<Int>()
        fun kill() { dead = (1..now).toSet() }
        override fun wrap(plain: ByteArray) = if (busy) throw IOException("busy") else plain.reversedArray() + (++now).toByte()
        override fun unwrap(wrapped: ByteArray): ByteArray = when {
            busy -> throw IOException("busy")
            wrapped.last().toInt() in dead -> throw IllegalStateException("lost")
            else -> wrapped.dropLast(1).reversed().toByteArray()
        }
        override fun isBusy(error: Throwable) = error is IOException
    }

    private lateinit var dir: File
    private val phone = Phone()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val file get() = File(dir, "account.bin")

    @Before fun setUp() { dir = Files.createTempDirectory("account").toFile() }
    @After fun tearDown() { scope.cancel(); dir.deleteRecursively() }

    private fun account(retries: List<Long> = emptyList()) = Account(dir, DataKeyStore(dir, phone), scope, retries = retries)
    private fun until(what: () -> Boolean) = runBlocking { withTimeout(5_000) { while (!what()) delay(10) } }
    private fun asides() = dir.listFiles()!!.filter { it.name.startsWith("account.bin.unreadable") }
    private fun signedInAs(token: String) {
        assertTrue(account().save(SignIn(Instance(api = "https://example.org/api"), "$token")))
        until { file.exists() }
    }

    @Test fun keptSealedAndReadAgain() {
        assertNull(account().token())
        signedInAs("token-one")
        assertTrue(SealedFile.isSealed(file.readBytes()))
        assertFalse(String(file.readBytes(), Charsets.ISO_8859_1).contains("token-one"))
        val a = account()
        assertEquals("token-one", a.token())
        assertFalse(a.unreadable.value)
    }

    @Test fun aBusyPhoneIsNotSignedOutAndOpensByItself() {
        signedInAs("token-one")
        val before = file.readBytes()
        phone.busy = true
        val a = account(retries = listOf(300L, 300L))
        assertNull(a.token())
        assertTrue(a.unreadable.value)
        assertFalse(a.mayStartNew.value)
        // Signing in now would take the place of what is only out of reach.
        assertFalse(a.save(SignIn(Instance(api = "https://example.org/api"), "token-two")))
        assertArrayEquals(before, file.readBytes())
        phone.busy = false
        until { !a.unreadable.value }
        assertEquals("token-one", a.token())
        assertTrue(asides().isEmpty())
    }

    @Test fun aLostKeyChangesNothingUntilYouChooseIt() {
        signedInAs("token-one")
        phone.kill()
        val before = file.readBytes()
        val a = account()
        assertNull(a.token())
        assertTrue(a.unreadable.value)
        assertTrue(a.mayStartNew.value)
        assertArrayEquals(before, file.readBytes())
        assertTrue(runBlocking { a.startNew() })
        assertArrayEquals(before, asides().single().readBytes())
        assertFalse(a.unreadable.value)
        assertNull(a.token())
        // The key works again before a new sign-in: signed in as before.
        phone.dead = emptySet()
        assertEquals("token-one", account().token())
        assertTrue(asides().isEmpty())
    }

    @Test fun aNewSignInCountsWhenTheOldOneComesBack() {
        signedInAs("token-one")
        phone.kill()
        val a = account()
        assertNull(a.token())
        assertTrue(runBlocking { a.startNew() })
        assertTrue(a.save(SignIn(Instance(api = "https://example.org/api"), "token-two")))
        until { file.exists() }
        assertEquals("token-two", account().token())
        phone.dead = emptySet()
        assertEquals("token-two", account().token())
    }

    @Test fun aCopyAnEarlierVersionSetAsideComesBack() {
        signedInAs("token-one")
        assertTrue(file.renameTo(File(dir, "account.bin.unreadable")))
        assertEquals("token-one", account().token())
    }

    @Test fun forgettingLeavesNoCopy() {
        signedInAs("token-one")
        file.copyTo(File(dir, "account.bin.unreadable"))
        file.copyTo(File(dir, "account.bin.unreadable-5"))
        val a = account()
        assertEquals("token-one", a.token())
        assertTrue(runBlocking { a.forget() })
        assertNull(a.token())
        assertTrue(dir.listFiles()!!.none { it.name.startsWith("account.bin") })
        assertNull(account().token())
    }
}
