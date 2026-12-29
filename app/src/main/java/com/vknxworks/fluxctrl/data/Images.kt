package com.vknxworks.fluxctrl.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.system.ErrnoException
import android.system.OsConstants
import android.util.LruCache
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import com.vknxworks.fluxctrl.data.flux.ApiError
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Pictures from the Fluxer server's media proxy (avatars, icons, emoji, attachments, previews): fetched without the
 * token (attachments the API serves itself get it, as on Linux), kept in memory (a few dozen MB at most) and on disk in the app's cache
 * (trimmed to 150 MB, removed on sign-out). Files to play or save are downloaded to the cache too.
 */
class Images(context: Context, private val http: () -> OkHttpClient, private val token: () -> String?, private val api: () -> String?) {
    private val dir = File(context.cacheDir, "img").apply { mkdirs() }
    private val files = File(context.cacheDir, "files").apply { mkdirs() }
    private val mem = object : LruCache<String, Bitmap>(maxOf(16, (Runtime.getRuntime().maxMemory() / 8 / 1024).toInt())) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount / 1024
    }
    private val inFlight = HashMap<String, CompletableDeferred<Bitmap?>>()

    private fun hash(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)

    /** Where a picture is kept on disk (for notification icons). */
    fun diskPath(url: String): File = File(dir, hash(url))

    fun cached(url: String, maxPx: Int): Bitmap? = mem.get("$maxPx|$url")

    private fun fetchBytes(url: String): ByteArray {
        val req = request(url).header("Accept", "image/webp,image/png,image/*;q=0.8,*/*;q=0.5").build()
        http().newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            return r.body?.bytes() ?: ByteArray(0)
        }
    }

    private fun request(url: String): Request.Builder {
        val b = Request.Builder().url(url).header("User-Agent", com.vknxworks.fluxctrl.data.flux.Rest.USER_AGENT)
        val a = api()
        val t = token()
        if (a != null && t != null && url.startsWith(a)) b.header("Authorization", t)
        return b
    }

    /** The picture at [url], at most [maxPx] on its longer side; null when it can't be loaded. */
    suspend fun load(url: String, maxPx: Int = 1600): Bitmap? {
        val key = "$maxPx|$url"
        mem.get(key)?.let { return it }
        val (wait, mine) = synchronized(inFlight) {
            val existing = inFlight[key]
            if (existing != null) existing to false else CompletableDeferred<Bitmap?>().also { inFlight[key] = it } to true
        }
        if (!mine) return wait.await()
        val bmp = withContext(Dispatchers.IO) {
            runCatching {
                val f = diskPath(url)
                val bytes = if (f.exists()) f.readBytes().also { f.setLastModified(System.currentTimeMillis()) } else fetchBytes(url).also { b ->
                    val tmp = File(dir, f.name + ".tmp")
                    tmp.writeBytes(b)
                    tmp.renameTo(f)
                }
                decode(bytes, maxPx)
            }.getOrNull()
        }
        if (bmp != null) mem.put(key, bmp)
        synchronized(inFlight) { inFlight.remove(key) }
        wait.complete(bmp)
        return bmp
    }

    /** The raw file of a picture (for animated GIFs and stickers), downloaded first when needed. */
    suspend fun file(url: String): File? = withContext(Dispatchers.IO) {
        runCatching {
            val f = diskPath(url)
            if (!f.exists()) {
                val tmp = File(dir, f.name + ".tmp")
                tmp.writeBytes(fetchBytes(url))
                tmp.renameTo(f)
            }
            f
        }.getOrNull()
    }

    private fun decode(bytes: ByteArray, maxPx: Int): Bitmap? {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, o)
        var sample = 1
        while (maxOf(o.outWidth, o.outHeight) / (sample * 2) >= maxPx) sample *= 2
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }

    /** Downloads a file (attachment, voice message, video) to the cache; its path. */
    suspend fun download(url: String, name: String): File = withContext(Dispatchers.IO) {
        val safe = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(80).ifEmpty { "file" }
        val f = File(files, hash(url).take(16) + "-" + safe)
        if (!f.exists()) {
            val req = request(url).build()
            try {
                http().newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw ApiError.Http(r.code, "", "")
                    val tmp = File(files, f.name + ".tmp")
                    r.body?.byteStream()?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: throw IOException("empty")
                    tmp.renameTo(f)
                }
            } catch (e: IOException) {
                // The phone's storage is full: not the connection.
                if ((e.cause as? ErrnoException)?.errno == OsConstants.ENOSPC) throw e
                throw ApiError.Network(e.javaClass.simpleName)
            }
        }
        f
    }

    /** Keeps the disk cache under 150 MB (oldest first). */
    fun trimDisk() {
        val all = ((dir.listFiles()?.toList() ?: emptyList()) + (files.listFiles()?.toList() ?: emptyList())).sortedBy { it.lastModified() }
        var total = all.sumOf { it.length() }
        for (f in all) {
            if (total < 150L * 1024 * 1024) break
            total -= f.length()
            f.delete()
        }
    }

    /** Everything goes (sign-out, "Forgot PIN?"). */
    fun clear() {
        mem.evictAll()
        dir.listFiles()?.forEach { it.delete() }
        files.listFiles()?.forEach { it.delete() }
    }
}
