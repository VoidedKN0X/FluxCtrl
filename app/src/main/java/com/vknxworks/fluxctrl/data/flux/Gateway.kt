package com.vknxworks.fluxctrl.data.flux

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.onTimeout
import kotlinx.coroutines.selects.select
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import kotlin.random.Random

/** Where the Gateway connection is. */
sealed interface ConnState {
    data object Connecting : ConnState
    data object Connected : ConnState

    /** Waiting this many seconds before trying again. */
    data class Waiting(val secs: Long) : ConnState

    /** The token was refused (4004): sign in again. */
    data object AuthFailed : ConnState
    data object Stopped : ConnState
}

sealed interface GatewayEvent {
    data class Dispatch(val name: String, val data: JsonElement) : GatewayEvent
    data class State(val state: ConnState) : GatewayEvent

    /** Opcode 12: a refused voice join (code, message). */
    data class Error(val code: String, val message: String) : GatewayEvent
}

/**
 * The Gateway (docs.fluxer.com/gateway): one WebSocket with JSON payloads. Hello, then a heartbeat every
 * `heartbeat_interval` ms (the only regular wake-up); Identify for a new session or Resume within a minute of a drop;
 * opcode 7 asks for a reconnect, opcode 9 for a fresh Identify; a refused token (4004) stops it. In the background it
 * identifies without typing, presence and member-list traffic. A port of FluxCtrl for Linux's gateway.rs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class Gateway(
    private val http: OkHttpClient,
    private val url: String,
    private val token: String,
    /** Background mode: no typing or presence events. */
    private val background: Boolean,
    scope: CoroutineScope,
    private val onEvent: suspend (GatewayEvent) -> Unit,
) {
    private sealed interface Cmd {
        data class Send(val v: JsonElement) : Cmd
        data object Check : Cmd
        data object Stop : Cmd
    }

    private sealed interface In {
        data class Text(val t: String) : In
        data class Bin(val b: ByteArray) : In
        data class Closed(val code: Int) : In
    }

    private enum class Outcome { Resume, Identify, AuthFailed, Stop }

    private class Session(val id: String, var seq: Long?, var droppedAt: Long = 0)

    private val cmds = Channel<Cmd>(Channel.UNLIMITED)
    private var session: Session? = null
    private var backoff = 1L
    private val job: Job = scope.launch { run() }

    /** Sends a Gateway command ([op] with data [d]). */
    fun send(op: Int, d: JsonElement) {
        cmds.trySend(Cmd.Send(jsonOf("op" to op, "d" to d)))
    }

    /** Heartbeat now and reconnect unless the server answers within a few seconds (network changed, phone woke up). */
    fun check() {
        cmds.trySend(Cmd.Check)
    }

    /** Closes the session (you show offline here at once). */
    fun stop() {
        cmds.trySend(Cmd.Stop)
    }

    val isRunning: Boolean get() = job.isActive

    private suspend fun run() {
        while (true) {
            onEvent(GatewayEvent.State(ConnState.Connecting))
            val full = "$url${if (url.contains('?')) '&' else '?'}v=$API_VERSION&encoding=json"
            val outcome = connection(full)
            session?.droppedAt = System.currentTimeMillis()
            when (outcome) {
                Outcome.Stop -> {
                    onEvent(GatewayEvent.State(ConnState.Stopped))
                    return
                }
                Outcome.AuthFailed -> {
                    onEvent(GatewayEvent.State(ConnState.AuthFailed))
                    return
                }
                Outcome.Identify -> session = null
                Outcome.Resume -> {}
            }
            // Wait before the next try (doubling up to a minute, with jitter), unless told to stop.
            val wait = backoff + Random.nextLong(maxOf(backoff, 2))
            backoff = minOf(backoff * 2, 60)
            onEvent(GatewayEvent.State(ConnState.Waiting(wait)))
            val until = System.currentTimeMillis() + wait * 1000
            var go = false
            while (!go) {
                val left = until - System.currentTimeMillis()
                if (left <= 0) break
                val c = select<Cmd?> {
                    cmds.onReceive { it }
                    onTimeout(left) { null }
                }
                when (c) {
                    null -> go = true
                    Cmd.Stop -> {
                        onEvent(GatewayEvent.State(ConnState.Stopped))
                        return
                    }
                    // The network came back: try at once.
                    Cmd.Check -> go = true
                    is Cmd.Send -> {}
                }
            }
        }
    }

    private suspend fun connection(full: String): Outcome {
        val incoming = Channel<In>(Channel.UNLIMITED)
        val req = runCatching {
            Request.Builder().url(full).header("User-Agent", Rest.USER_AGENT).build()
        }.getOrNull() ?: return Outcome.Resume
        val ws = http.newWebSocket(req, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                incoming.trySend(In.Text(text))
            }
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                incoming.trySend(In.Bin(bytes.toByteArray()))
            }
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                incoming.trySend(In.Closed(code))
                webSocket.close(1000, null)
            }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                incoming.trySend(In.Closed(1006))
            }
        })
        var interval = 0L
        var nextBeat = Long.MAX_VALUE
        var acked = true
        var checkDeadline = Long.MAX_VALUE
        val sent = ArrayDeque<Long>()
        val connectBy = System.currentTimeMillis() + 20_000
        var hello = false
        // Commands wait for READY or RESUMED (a socket that hasn't identified yet can't take them).
        var identified = false
        val queued = mutableListOf<JsonElement>()
        fun close(code: Int) {
            ws.close(code, null)
        }
        fun beat() = ws.send(jsonOf("op" to 1, "d" to session?.seq).toString())
        try {
            while (true) {
                val now = System.currentTimeMillis()
                val deadline = minOf(nextBeat, checkDeadline, if (hello) Long.MAX_VALUE else connectBy)
                val ev = select<Any?> {
                    incoming.onReceive { it }
                    cmds.onReceive { it }
                    if (deadline != Long.MAX_VALUE) onTimeout(maxOf(0, deadline - now)) { null }
                }
                when (ev) {
                    null -> {
                        val t = System.currentTimeMillis()
                        if (!hello && t >= connectBy) {
                            ws.cancel()
                            return Outcome.Resume
                        }
                        if (t >= checkDeadline) {
                            close(4000)
                            return Outcome.Resume
                        }
                        if (t >= nextBeat) {
                            if (!acked) {
                                // No answer to the last heartbeat: a dead ("zombied") connection.
                                close(4000)
                                return Outcome.Resume
                            }
                            acked = false
                            if (!beat()) return Outcome.Resume
                            nextBeat = t + interval
                        }
                    }
                    is In.Closed -> {
                        return when (ev.code) {
                            4004 -> Outcome.AuthFailed
                            in 4010..4012 -> Outcome.Stop
                            4007, 4009 -> Outcome.Identify
                            else -> Outcome.Resume
                        }
                    }
                    is In -> {
                        val text = when (ev) {
                            is In.Text -> ev.t
                            else -> continue
                        }
                        val p = runCatching { PlainJson.parseToJsonElement(text) }.getOrNull() ?: continue
                        when (p["op"].long()) {
                            10L -> {
                                hello = true
                                interval = maxOf(p["d"]["heartbeat_interval"].long() ?: 41_250, 1000)
                                // The first heartbeat after a random part of the interval, then every interval.
                                nextBeat = System.currentTimeMillis() + Random.nextLong(interval)
                                acked = true
                                // Resume within a minute of the drop, otherwise a new session.
                                val s = session?.takeIf { it.seq != null && System.currentTimeMillis() - it.droppedAt < 55_000 }
                                val first = if (s != null) jsonOf("op" to 6, "d" to mapOf("token" to token, "session_id" to s.id, "seq" to s.seq)) else identify()
                                if (!ws.send(first.toString())) return Outcome.Resume
                            }
                            11L -> {
                                acked = true
                                checkDeadline = Long.MAX_VALUE
                            }
                            1L -> if (!beat()) return Outcome.Resume
                            7L -> {
                                close(4000)
                                return Outcome.Resume
                            }
                            9L -> {
                                session = null
                                identified = false
                                delay(1000 + Random.nextLong(4000))
                                if (!ws.send(identify().toString())) return Outcome.Resume
                            }
                            12L -> onEvent(GatewayEvent.Error(p["d"]["code"].str() ?: "", p["d"]["message"].str() ?: ""))
                            0L -> {
                                val name = p["t"].str() ?: ""
                                val seq = p["s"].long()
                                val data = p["d"] ?: JsonNull
                                if (name == "READY") session = Session(data["session_id"].str() ?: "", seq)
                                if (seq != null) session?.seq = seq
                                if (name == "READY" || name == "RESUMED") {
                                    identified = true
                                    for (q in queued) ws.send(q.toString())
                                    queued.clear()
                                    backoff = 1
                                    onEvent(GatewayEvent.State(ConnState.Connected))
                                }
                                onEvent(GatewayEvent.Dispatch(name, data))
                            }
                        }
                    }
                    Cmd.Stop -> {
                        close(1000)
                        return Outcome.Stop
                    }
                    Cmd.Check -> if (interval > 0) {
                        if (!beat()) return Outcome.Resume
                        checkDeadline = System.currentTimeMillis() + 6000
                    }
                    is Cmd.Send -> {
                        if (!identified) {
                            if (queued.size < 50) queued += ev.v
                            continue
                        }
                        val t = System.currentTimeMillis()
                        while (sent.isNotEmpty() && t - sent.first() > 60_000) sent.removeFirst()
                        // Over the budget (120 a minute): drop it rather than be disconnected.
                        if (sent.size >= 100) continue
                        sent.addLast(t)
                        if (!ws.send(ev.v.toString())) return Outcome.Resume
                    }
                }
            }
        } finally {
            ws.cancel()
        }
    }

    private fun identify(): JsonObject = jsonOf(
        "op" to 2,
        "d" to linkedMapOf(
            "token" to token,
            "properties" to mapOf("os" to "Android", "browser" to "FluxCtrl", "device" to "FluxCtrl", "mobile" to true),
            "flags" to FLAGS,
            "ignored_events" to if (background) IGNORED_IN_BACKGROUND else emptyList(),
        ),
    )

    companion object {
        const val API_VERSION = 1

        /** Session flags: CHANNEL_THREADS (threads and forums). */
        const val FLAGS = 1L shl 2

        val IGNORED_IN_BACKGROUND = listOf("TYPING_START", "PRESENCE_UPDATE", "GUILD_MEMBER_LIST_UPDATE", "MESSAGE_REACTION_ADD", "MESSAGE_REACTION_REMOVE")

        /** Op 14 (Lazy Request): the community is active (its events, typing) and a channel's member list window. */
        fun subscriptions(guild: Long, channel: Long?, pages: Int): JsonObject {
            val sub = linkedMapOf<String, Any?>("active" to true, "typing" to true)
            if (channel != null) sub["member_list_channels"] = mapOf(channel.toString() to (0 until maxOf(pages, 1)).map { p -> listOf(p * 100, p * 100 + 99) })
            return jsonOf("subscriptions" to mapOf(guild.toString() to sub))
        }

        /** Op 8: members whose name starts with [query] (mention suggestions), with presences. */
        fun requestMembers(guild: Long, query: String, nonce: String) =
            jsonOf("guild_id" to guild.toString(), "query" to query, "limit" to 25, "presences" to true, "nonce" to nonce)

        /** Op 8: these members (authors of shown messages that aren't known yet). */
        fun requestMemberIds(guild: Long, ids: List<Long>) =
            jsonOf("guild_id" to guild.toString(), "user_ids" to ids.map { it.toString() }, "presences" to true, "nonce" to Snowflake.nonce())

        /** Op 3: your status, with the custom status. */
        fun presence(status: String, custom: JsonElement?): JsonObject {
            val d = linkedMapOf<String, Any?>("status" to status, "afk" to false, "mobile" to true)
            if (custom != null) d["custom_status"] = custom
            return jsonOf(*d.toList().toTypedArray())
        }

        /** Op 4: join ([channel]) or leave (null) voice. */
        fun voiceState(guild: Long?, channel: Long?, connection: String?, mute: Boolean, video: Boolean, p2p: Boolean?): JsonObject {
            val d = linkedMapOf<String, Any?>(
                "guild_id" to guild?.toString(), "channel_id" to channel?.toString(), "self_mute" to mute, "self_deaf" to false, "self_video" to video, "is_mobile" to true,
            )
            if (connection != null) d["connection_id"] = connection
            if (p2p != null) d["p2p"] = p2p
            return jsonOf(*d.toList().toTypedArray())
        }
    }
}
