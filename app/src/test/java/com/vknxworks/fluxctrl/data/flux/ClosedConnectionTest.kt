package com.vknxworks.fluxctrl.data.flux

import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

/** A server that ends a connection after half a second without a request, as many do after a few. */
class ClosedConnectionTest {
    private val taken = CopyOnWriteArrayList<String>()

    private fun serve(server: ServerSocket) = thread(isDaemon = true) {
        while (true) {
            val c = runCatching { server.accept() }.getOrNull() ?: break
            c.soTimeout = 500
            thread(isDaemon = true) {
                runCatching {
                    val input = c.getInputStream()
                    while (true) {
                        val head = StringBuilder()
                        while (!head.endsWith("\r\n\r\n")) { val b = input.read(); if (b < 0) return@runCatching; head.append(b.toChar()) }
                        var left = Regex("(?i)content-length: (\\d+)").find(head)?.groupValues?.get(1)?.toInt() ?: 0
                        while (left-- > 0) input.read()
                        taken += head.substring(0, head.indexOf(" HTTP/"))
                        val answer = "{}"
                        c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Type: application/json\r\nContent-Length: ${answer.length}\r\n\r\n$answer".toByteArray())
                    }
                }
                runCatching { c.close() }
            }
        }
    }

    @Test fun aChangeAfterAPauseArrivesOnce() = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")).use { server ->
        serve(server)
        val rest = Rest(Instance(origin = "http://127.0.0.1:${server.localPort}", api = "http://127.0.0.1:${server.localPort}/api", media = ""), "token.for-tests-only", OkHttpClient())
        runBlocking {
            val changes = listOf<Pair<String, suspend () -> Unit>>(
                "POST" to { rest.send(1, "hello", null, emptyList(), emptyList(), false, "1") },
                "DELETE" to { rest.deleteMessage(1, 2) },
            )
            for ((method, change) in changes) {
                rest.get("/users/@me")
                Thread.sleep(1200)
                taken.clear()
                change()
                assertEquals(listOf(method), taken.map { it.substringBefore(' ') })
            }
        }
    }
}
