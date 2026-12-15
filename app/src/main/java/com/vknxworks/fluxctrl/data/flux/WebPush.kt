package com.vknxworks.fluxctrl.data.flux

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.SecureRandom
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Web Push message encryption (RFC 8291, "aes128gcm" records of RFC 8188), the way Fluxer sends notifications to a
 * UnifiedPush endpoint: FluxCtrl makes a P-256 key pair and a 16-byte auth secret, registers the public half, and
 * opens each record with the private half. A port of FluxCtrl for Linux's webpush.rs (same RFC test vector), with
 * the platform's own crypto.
 */
class WebPushKeys(val private: ECPrivateKey, val public: ByteArray, val auth: ByteArray) {
    fun publicB64(): String = b64u.encodeToString(public)
    fun authB64(): String = b64u.encodeToString(auth)

    /** For sealed storage: private scalar, public point and auth secret, base64url, separated by dots. */
    fun toSecret(): String = listOf(scalar(private.s), public, auth).joinToString(".") { b64u.encodeToString(it) }

    companion object {
        private val b64u = Base64.getUrlEncoder().withoutPadding()
        private val b64d = Base64.getUrlDecoder()

        val P256: ECParameterSpec by lazy {
            AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }.getParameterSpec(ECParameterSpec::class.java)
        }

        private fun scalar(v: BigInteger): ByteArray {
            val b = v.toByteArray()
            return when {
                b.size == 32 -> b
                b.size > 32 -> b.copyOfRange(b.size - 32, b.size)
                else -> ByteArray(32 - b.size) + b
            }
        }

        /** The uncompressed point (65 bytes) of a public key. */
        fun encode(p: ECPoint): ByteArray = byteArrayOf(4) + scalar(p.affineX) + scalar(p.affineY)

        fun publicKey(raw: ByteArray): ECPublicKey? {
            if (raw.size != 65 || raw[0] != 4.toByte()) return null
            val pt = ECPoint(BigInteger(1, raw.copyOfRange(1, 33)), BigInteger(1, raw.copyOfRange(33, 65)))
            return runCatching { KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(pt, P256)) as ECPublicKey }.getOrNull()
        }

        fun privateKey(d: ByteArray): ECPrivateKey = KeyFactory.getInstance("EC").generatePrivate(ECPrivateKeySpec(BigInteger(1, d), P256)) as ECPrivateKey

        fun generate(): WebPushKeys {
            val kp = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1"), SecureRandom()) }.generateKeyPair()
            val auth = ByteArray(16).also { SecureRandom().nextBytes(it) }
            return WebPushKeys(kp.private as ECPrivateKey, encode((kp.public as ECPublicKey).w), auth)
        }

        fun fromSecret(s: String): WebPushKeys? = runCatching {
            val (a, b, c) = s.trim().split('.').also { require(it.size == 3) }
            val auth = b64d.decode(c)
            require(auth.size == 16)
            WebPushKeys(privateKey(b64d.decode(a)), b64d.decode(b), auth)
        }.getOrNull()
    }
}

object WebPush {
    private fun hmac(key: ByteArray, vararg parts: ByteArray): ByteArray {
        val m = Mac.getInstance("HmacSHA256")
        m.init(SecretKeySpec(key, "HmacSHA256"))
        for (p in parts) m.update(p)
        return m.doFinal()
    }

    /** HKDF with SHA-256 for outputs of at most 32 bytes: one expand block. */
    private fun hkdf(salt: ByteArray, ikm: ByteArray, info: ByteArray, len: Int): ByteArray =
        hmac(hmac(salt, ikm), info, byteArrayOf(1)).copyOf(len)

    /** Opens one aes128gcm Web Push record; null when it isn't for these keys. */
    fun decrypt(keys: WebPushKeys, body: ByteArray): ByteArray? {
        if (body.size < 21) return null
        val salt = body.copyOfRange(0, 16)
        val rs = ((body[16].toInt() and 0xFF) shl 24) or ((body[17].toInt() and 0xFF) shl 16) or ((body[18].toInt() and 0xFF) shl 8) or (body[19].toInt() and 0xFF)
        val idlen = body[20].toInt() and 0xFF
        if (idlen != 65 || body.size < 21 + idlen || rs < 18) return null
        val sender = body.copyOfRange(21, 21 + idlen)
        val ciphertext = body.copyOfRange(21 + idlen, body.size)
        val senderKey = WebPushKeys.publicKey(sender) ?: return null
        val shared = runCatching {
            KeyAgreement.getInstance("ECDH").run {
                init(keys.private)
                doPhase(senderKey, true)
                generateSecret()
            }
        }.getOrNull() ?: return null
        val ikm = hkdf(keys.auth, shared, "WebPush: info".toByteArray() + byteArrayOf(0) + keys.public + sender, 32)
        val cek = hkdf(salt, ikm, "Content-Encoding: aes128gcm".toByteArray() + byteArrayOf(0), 16)
        val baseNonce = hkdf(salt, ikm, "Content-Encoding: nonce".toByteArray() + byteArrayOf(0), 12)
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        var off = 0
        while (off < ciphertext.size) {
            val chunk = ciphertext.copyOfRange(off, minOf(off + rs, ciphertext.size))
            val nonce = baseNonce.copyOf()
            for (k in 0 until 8) nonce[4 + k] = (nonce[4 + k].toInt() xor ((i.toLong() shr (8 * (7 - k))).toInt() and 0xFF)).toByte()
            val plain = runCatching {
                Cipher.getInstance("AES/GCM/NoPadding").run {
                    init(Cipher.DECRYPT_MODE, SecretKeySpec(cek, "AES"), GCMParameterSpec(128, nonce))
                    doFinal(chunk)
                }
            }.getOrNull() ?: return null
            // Padding: the data, a delimiter (2 for the last record, 1 otherwise), then zeros.
            var end = plain.size
            while (end > 0 && plain[end - 1] == 0.toByte()) end--
            if (end == 0) return null
            val delim = plain[end - 1].toInt()
            if (delim != 1 && delim != 2) return null
            out.write(plain, 0, end - 1)
            off += rs
            i++
        }
        return out.toByteArray()
    }

    /** What a decrypted Fluxer push says. */
    sealed interface Push {
        data class Clear(val channel: Long) : Push
        data class Ring(val channel: Long, val caller: String?) : Push
        data class Message(val channel: Long, val title: String, val body: String) : Push
        data object Other : Push
    }

    /** Reads a decrypted push (as FluxCtrl for Linux's handle_push does). */
    fun parse(plain: ByteArray): Push {
        val p = runCatching { PlainJson.parseToJsonElement(String(plain, Charsets.UTF_8)) }.getOrNull() ?: return Push.Other
        val data = p["data"]
        val cid = data.idOf("channel_id") ?: return Push.Other
        return when (p["type"].str() ?: data["type"].str()) {
            "notification_clear" -> Push.Clear(cid)
            "call_ring" -> Push.Ring(cid, data["caller_name"].str())
            else -> Push.Message(cid, p["title"].str() ?: "Fluxer", p["body"].str().orEmpty())
        }
    }
}
