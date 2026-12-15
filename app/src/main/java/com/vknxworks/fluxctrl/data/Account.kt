package com.vknxworks.fluxctrl.data

import com.vknxworks.fluxctrl.data.crypto.DataKeyStore
import com.vknxworks.fluxctrl.data.crypto.SealedFile
import com.vknxworks.fluxctrl.data.flux.DJson
import com.vknxworks.fluxctrl.data.flux.Instance
import kotlinx.serialization.Serializable
import java.io.File

/** What a sign-in keeps: the server (as discovered) and the session token. */
@Serializable
data class SignIn(val instance: Instance = Instance(), val token: String = "", val userId: String = "", val username: String = "")

/**
 * Your Fluxer sign-in: the server and the session token, sealed at rest with the app's data key (AES-256-GCM, the key
 * wrapped by the Android Keystore; FluxCtrl for Linux keeps the token in the keyring), read once per start. Nothing
 * else about the account is stored: everything else comes from the server each time. A file that can't be opened is
 * moved aside, never overwritten.
 */
class Account(dir: File, private val keys: DataKeyStore) {
    private val file = File(dir, "account.bin")
    private val tmp = File(dir, "account.bin.tmp")

    @Volatile
    private var cached: SignIn? = null

    @Volatile
    private var read = false

    /** The token, if you're signed in. */
    fun token(): String? = current()?.token

    /** The server you're signed in to. */
    fun instance(): Instance? = current()?.instance

    @Synchronized
    fun current(): SignIn? {
        if (read) return cached
        read = true
        if (!file.exists()) return null
        val key = keys.get(create = false) ?: return null
        cached = try {
            DJson.decodeFromString(SignIn.serializer(), String(SealedFile.open(key, file.readBytes()), Charsets.UTF_8)).takeIf { it.token.isNotEmpty() && it.instance.api.isNotEmpty() }
        } catch (e: Exception) {
            // Can't be opened (the Keystore key is gone): kept aside rather than overwritten, and you sign in again.
            file.renameTo(File(file.parentFile, "account.bin.unreadable"))
            null
        }
        return cached
    }

    val signedIn: Boolean get() = token() != null

    /** Keeps a new sign-in. False when it couldn't be sealed. */
    @Synchronized
    fun save(token: SignIn): Boolean {
        val key = keys.get(create = true) ?: return false
        val sealed = SealedFile.sealChecked(key, DJson.encodeToString(SignIn.serializer(), token).toByteArray(Charsets.UTF_8)) ?: return false
        return try {
            SealedFile.writeAtomic(file, tmp, sealed)
            cached = token
            read = true
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Forgets the token here (the server ends the session separately, see Session.signOut). */
    @Synchronized
    fun forget() {
        file.delete()
        tmp.delete()
        File(file.parentFile, "account.bin.unreadable").delete()
        cached = null
        read = true
    }
}
