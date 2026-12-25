package com.vknxworks.fluxctrl.data

import com.vknxworks.fluxctrl.data.crypto.DataKeyStore
import com.vknxworks.fluxctrl.data.crypto.Kept
import com.vknxworks.fluxctrl.data.crypto.KeptFile
import com.vknxworks.fluxctrl.data.flux.DJson
import com.vknxworks.fluxctrl.data.flux.Instance
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable

/** What a sign-in keeps: the server (as discovered) and the session token. */
@Serializable
data class SignIn(val instance: Instance = Instance(), val token: String = "", val userId: String = "", val username: String = "")

/**
 * Your Fluxer sign-in: the server and the session token, sealed at rest with the app's data key (AES-256-GCM, the key wrapped by the
 * Android Keystore; FluxCtrl for Linux keeps it in the keyring), read once per start. Nothing else about the account is
 * stored: everything else comes from the server each time.
 *
 * A sign-in that can't be opened is not the same as being signed out: the file stays as it is ([unreadable]), it is tried
 * again, and only you can choose to sign in again without it ([startNew]).
 */
class Account(dir: File, keys: DataKeyStore, scope: CoroutineScope, onNotSaved: () -> Unit = {}, retries: List<Long>? = null) {
    @Volatile
    private var cached: SignIn = SignIn()
    private val kept = file(dir, keys).let { f ->
        if (retries == null) Kept(f, SignIn(), keys, scope, onChange = { cached = it }, onNotSaved = onNotSaved)
        else Kept(f, SignIn(), keys, scope, onChange = { cached = it }, onNotSaved = onNotSaved, retries = retries)
    }

    /** The file has been read, or can't be opened ([unreadable]). */
    val ready: StateFlow<Boolean> = kept.ready

    /** You were signed in and the sign-in can't be opened now. */
    val unreadable: StateFlow<Boolean> = kept.unreadable
    val mayStartNew: StateFlow<Boolean> = kept.mayStartEmpty

    init {
        kept.start()
    }

    fun token(): String? = current()?.token

    /** The server you're signed in to. */
    fun instance(): Instance? = current()?.instance

    /** The sign-in, or null when signed out or when it can't be opened. Waits for the first read. */
    fun current(): SignIn? {
        if (!ready.value) runBlocking { ready.first { it } }
        return cached.takeIf { it.token.isNotEmpty() && it.instance.api.isNotEmpty() }
    }

    val signedIn: Boolean get() = current() != null

    /** Keeps a new sign-in (it counts at once and is written in the background). False while the old one can't be opened. */
    fun save(signIn: SignIn): Boolean {
        if (!ready.value) runBlocking { ready.first { it } }
        if (unreadable.value) return false
        kept.post { signIn }
        return true
    }

    /** "Try again". */
    fun retry() = kept.retry()

    /** Your choice: keeps what can't be opened aside, to sign in again. False: that didn't work, nothing changed. */
    suspend fun startNew(): Boolean = kept.startEmpty()

    /** Forgets the sign-in here, with every copy (the server ends the session separately, see Session.signOut). False when a file stays. */
    suspend fun forget(): Boolean {
        if (runCatching { kept.wipe() }.isFailure) return false
        cached = SignIn()
        return true
    }

    companion object {
        internal fun file(dir: File, keys: DataKeyStore) = KeptFile(
            dir, "account.bin", keys, SignIn(),
            decode = { DJson.decodeFromString(SignIn.serializer(), it) },
            encode = { DJson.encodeToString(SignIn.serializer(), it) },
            // Signed in again meanwhile: that one counts.
            merge = { now, older -> if (now.token.isEmpty()) older else now },
        )
    }
}
