package com.vknxworks.fluxctrl.data.flux

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicInteger
import kotlin.concurrent.thread

/** A server that takes a change and ends the connection without an answer must have got it once. */
class SentOnceTest {
    /** How many times the server took a change ([kept]: over a connection that was used before). */
    private fun taken(kept: Boolean, change: suspend (Int, OkHttpClient) -> Unit): Int {
        val taken = AtomicInteger()
        val server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        thread(isDaemon = true) {
            while (true) {
                val c = runCatching { server.accept() }.getOrNull() ?: break
                thread(isDaemon = true) {
                    runCatching {
                        val r = c.getInputStream().bufferedReader()
                        while (true) {
                            val head = generateSequence { r.readLine()?.ifEmpty { null } }.toList().ifEmpty { break }
                            if (!head[0].startsWith("GET")) {
                                repeat(head.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0) { r.read() }
                                taken.incrementAndGet()
                                break
                            }
                            c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\n{}".toByteArray())
                        }
                    }
                    runCatching { c.close() }
                }
            }
        }
        val http = OkHttpClient()
        try {
            runBlocking {
                if (kept) client(server.localPort, http).get("/users/@me")
                val error = runCatching { change(server.localPort, http) }.exceptionOrNull()
                assertTrue("$error", error is ApiError.NoAnswer)
            }
        } finally {
            server.close()
        }
        return taken.get()
    }

    private fun client(port: Int, http: OkHttpClient) = Rest(Instance(origin = "http://127.0.0.1:$port", api = "http://127.0.0.1:$port/api", media = ""), "token.for-tests-only", http)

    @Test fun aChangeGoesOutOnce() {
        for (kept in listOf(false, true)) {
            assertEquals(1, taken(kept) { port, http -> client(port, http).send(1, "hello", null, emptyList(), emptyList(), false, "1") })
            assertEquals(1, taken(kept) { port, http -> client(port, http).send(1, "hello", null, listOf(Upload("a.txt", ByteArray(9))), emptyList(), false, "1") })
            assertEquals(1, taken(kept) { port, http -> client(port, http).deleteMessage(1, 2) })
        }
    }

    /** A proxy's sign-in page with "200 OK" isn't the server's answer; an empty one, {} and true are. */
    @Test fun aWebPageIsNoAnswer() {
        fun error(answer: String): Throwable? = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { server ->
            thread(isDaemon = true) {
                val c = runCatching { server.accept() }.getOrNull() ?: return@thread
                val r = c.getInputStream().bufferedReader()
                val head = generateSequence { r.readLine()?.ifEmpty { null } }.toList()
                repeat(head.firstOrNull { it.startsWith("Content-Length: ") }?.substringAfter(": ")?.toInt() ?: 0) { r.read() }
                c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: ${answer.length}\r\n\r\n$answer".toByteArray())
                c.close()
            }
            runBlocking { runCatching { client(server.localPort, OkHttpClient()).deleteMessage(1, 2) }.exceptionOrNull() }
        }
        for (answer in listOf("", "{}", "true")) assertEquals(answer, null, error(answer))
        assertTrue(error("\n<!doctype html><html><body>Sign in</body></html>") != null)
    }
}
