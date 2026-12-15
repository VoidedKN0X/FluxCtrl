package com.vknxworks.fluxctrl.data.flux

import java.util.Base64
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.JsonElement

/**
 * Fluxer's ALTCHA v2 proof-of-work check (docs.fluxer.com/topics/captcha): find the counter whose PBKDF2-SHA256 key,
 * from the challenge's nonce followed by the counter (4 bytes, big endian) and its salt, starts with `keyPrefix`. Nobody
 * is asked anything; the phone's cores share the work. A port of FluxCtrl for Linux's altcha.rs.
 */
object Altcha {
    fun hex(s: String): ByteArray? {
        if (s.length % 2 != 0) return null
        return ByteArray(s.length / 2) { i -> (s.substring(i * 2, i * 2 + 2).toIntOrNull(16) ?: return null).toByte() }
    }

    fun toHex(b: ByteArray): String = b.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    /** PBKDF2-HMAC-SHA256 of nonce‖counter with [salt] (a small, allocation-light version for the hot loop). */
    fun derive(nonce: ByteArray, counter: Long, salt: ByteArray, cost: Int, len: Int): ByteArray {
        val pw = ByteArray(nonce.size + 4)
        System.arraycopy(nonce, 0, pw, 0, nonce.size)
        val c = counter.toInt()
        pw[nonce.size] = (c ushr 24).toByte(); pw[nonce.size + 1] = (c ushr 16).toByte(); pw[nonce.size + 2] = (c ushr 8).toByte(); pw[nonce.size + 3] = c.toByte()
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(pw, "HmacSHA256"))
        val out = ByteArray(len)
        var block = 1
        var off = 0
        while (off < len) {
            mac.update(salt)
            mac.update(byteArrayOf((block ushr 24).toByte(), (block ushr 16).toByte(), (block ushr 8).toByte(), block.toByte()))
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 1 until cost) {
                u = mac.doFinal(u)
                for (k in t.indices) t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
            }
            val n = minOf(t.size, len - off)
            System.arraycopy(t, 0, out, off, n)
            off += n
            block++
        }
        return out
    }

    fun matches(key: ByteArray, prefixHex: String): Boolean =
        if (prefixHex.length % 2 == 0) {
            val p = hex(prefixHex) ?: return false
            key.size >= p.size && p.indices.all { key[it] == p[it] }
        } else toHex(key).startsWith(prefixHex)

    /**
     * Solves the `altcha_challenge` of a CAPTCHA_REQUIRED answer and returns the X-Captcha-Token value, or null when it
     * isn't a challenge FluxCtrl can solve (or nothing matched in 3 minutes).
     */
    fun solve(challenge: JsonElement, threads: Int = Runtime.getRuntime().availableProcessors().coerceIn(1, 8)): String? {
        val p = challenge["parameters"] ?: return null
        if (p["algorithm"].str() != "PBKDF2/SHA-256") return null
        val nonce = hex(p["nonce"].str() ?: return null) ?: return null
        val salt = hex(p["salt"].str() ?: return null) ?: return null
        val cost = (p["cost"].long() ?: return null).toInt()
        val len = (p["keyLength"].long() ?: 32).toInt()
        val prefix = (p["keyPrefix"].str() ?: return null).lowercase()
        if (prefix.isEmpty() || cost <= 0 || len <= 0 || len > 64) return null
        val start = System.currentTimeMillis()
        val found = AtomicBoolean(false)
        val result = AtomicLong(Long.MAX_VALUE)
        val pool = Executors.newFixedThreadPool(threads)
        try {
            val jobs = (0 until threads).map { t ->
                pool.submit {
                    var c = t.toLong()
                    while (!found.get() && c <= 0xFFFFFFFFL) {
                        if (System.currentTimeMillis() - start > 180_000) return@submit
                        if (matches(derive(nonce, c, salt, cost, len), prefix)) {
                            result.accumulateAndGet(c) { a, b -> minOf(a, b) }
                            found.set(true)
                            return@submit
                        }
                        c += threads
                    }
                }
            }
            jobs.forEach { runCatching { it.get() } }
        } finally {
            pool.shutdownNow()
        }
        val counter = result.get()
        if (counter == Long.MAX_VALUE) return null
        val key = derive(nonce, counter, salt, cost, len)
        val payload = jsonOf(
            "challenge" to jsonOf("parameters" to p, "signature" to challenge["signature"]),
            "solution" to jsonOf("counter" to counter, "derivedKey" to toHex(key), "time" to (System.currentTimeMillis() - start)),
        )
        return Base64.getEncoder().encodeToString(payload.toString().toByteArray(Charsets.UTF_8))
    }
}
