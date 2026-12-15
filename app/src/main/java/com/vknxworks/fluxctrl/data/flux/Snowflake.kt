package com.vknxworks.fluxctrl.data.flux

/** Snowflakes: Fluxer's IDs, 64-bit numbers sent as strings, with their creation time inside. */
object Snowflake {
    /** 2015-01-01T00:00:00Z, the first second of Fluxer (and Discord) time. */
    const val EPOCH_MS = 1_420_070_400_000L

    /** When the thing with this ID was made (Unix milliseconds). */
    fun timeMs(id: Long): Long = (id ushr 22) + EPOCH_MS

    /** The smallest ID made at [ms] (for "messages after this time" and nonces). */
    fun fromTimeMs(ms: Long): Long = (ms - EPOCH_MS).coerceAtLeast(0) shl 22

    fun nowMs(): Long = System.currentTimeMillis()

    /** A message nonce as the web client makes it: a snowflake for "now". */
    fun nonce(): String = fromTimeMs(nowMs()).toString()

    /** Days since the epoch (a read state's `last_viewed`). */
    fun daysSinceEpoch(): Long = (nowMs() - EPOCH_MS).coerceAtLeast(0) / 86_400_000
}
