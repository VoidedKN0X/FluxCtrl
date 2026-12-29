package com.vknxworks.fluxctrl.data

import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import com.vknxworks.fluxctrl.data.flux.ConnState
import com.vknxworks.fluxctrl.data.flux.Change
import com.vknxworks.fluxctrl.data.flux.Gateway
import com.vknxworks.fluxctrl.data.flux.GatewayEvent
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.MsgChange
import com.vknxworks.fluxctrl.data.flux.Notify
import com.vknxworks.fluxctrl.data.flux.Unsent
import com.vknxworks.fluxctrl.data.flux.send
import com.vknxworks.fluxctrl.data.flux.UserSettings
import com.vknxworks.fluxctrl.data.flux.preload
import com.vknxworks.fluxctrl.data.flux.userSettings
import com.vknxworks.fluxctrl.data.flux.Rest
import com.vknxworks.fluxctrl.data.flux.Snowflake
import com.vknxworks.fluxctrl.data.flux.Store
import com.vknxworks.fluxctrl.data.flux.ack
import com.vknxworks.fluxctrl.data.flux.ackBulk
import com.vknxworks.fluxctrl.data.flux.idOf
import com.vknxworks.fluxctrl.data.flux.jsonOf
import com.vknxworks.fluxctrl.data.flux.logout
import com.vknxworks.fluxctrl.data.flux.typing
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

/**
 * The signed-in session: the HTTP API and the Gateway, the state they build (applied on the main thread, so screens
 * read it directly), and what follows from events: screens redraw what changed, notifications come and go, read states
 * are acknowledged when you read, typing is sent while you type (at most every 8 seconds, unless turned off),
 * community subscriptions follow the screen you're on, and calls get their LiveKit grant. A port of FluxCtrl for
 * Linux's session.rs.
 */
class Session(
    private val app: com.vknxworks.fluxctrl.AppContainer,
    signIn: SignIn,
    /** Started without a window (after a restart): the Gateway identifies without typing and presence traffic. */
    private var background: Boolean = false,
) {
    private val main = Handler(Looper.getMainLooper())
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + CoroutineExceptionHandler { _, _ -> })
    val rest = Rest(signIn.instance, signIn.token, app.http)
    val store = Store()
    val ep get() = rest.instance

    /** Bumped (at most once a frame) whenever the store changed: Compose screens read it to redraw. */
    val rev = mutableIntStateOf(0)

    /** Every change, for screens that follow one channel precisely. */
    val changes = MutableSharedFlow<Change>(extraBufferCapacity = 512)
    val conn = MutableStateFlow<ConnState>(ConnState.Connecting)

    private var gateway: Gateway? = null
    var viewing: Long? = null
        private set
    private val typingSent = HashMap<Long, Long>()
    private var windowActive = true
    private var gwBackground = false
    private var preloaded = false
    private val wantMembers = HashMap<Long, MutableSet<Long>>()
    private val op8At = HashMap<Long, Long>()
    private var bumpPending = false

    /** The Gateway is closed while FluxCtrl is in the background without "Run in the background". */
    var paused = false
        private set

    init {
        rest.onUnauthorized = { main.post { tokenGone() } }
        store.notesTitle = app.context.getString(com.vknxworks.fluxctrl.R.string.personal_notes)
        connect()
    }

    private fun connect() {
        gwBackground = background
        val g = Gateway(app.http, rest.instance.gateway, rest.token, background, CoroutineScope(scope.coroutineContext + Dispatchers.Default)) { ev ->
            withContext(Dispatchers.Main.immediate) { onEvent(ev) }
        }
        gateway = g
    }

    /** A window opened on a session that started in the background: connect again with typing and presence. */
    fun foreground() {
        background = false
        if (gwBackground && !paused) {
            gateway?.stop()
            connect()
        }
    }

    fun me(): Long = store.me.id
    val ready: Boolean get() = store.ready

    private fun bump() {
        if (bumpPending) return
        bumpPending = true
        main.post {
            bumpPending = false
            rev.intValue++
        }
    }

    fun emit(ch: Change) {
        changes.tryEmit(ch)
        bump()
    }

    private fun onEvent(ev: GatewayEvent) {
        when (ev) {
            is GatewayEvent.State -> {
                conn.value = ev.state
                bump()
                if (ev.state == ConnState.AuthFailed) tokenGone()
            }
            is GatewayEvent.Error -> app.calls.onGatewayError(this, ev.code, ev.message)
            is GatewayEvent.Dispatch -> {
                val msg = if (ev.name == "MESSAGE_CREATE") Message.parse(ev.data) else null
                val list = store.apply(ev.name, ev.data)
                when (ev.name) {
                    "READY" -> {
                        viewing?.let { subscribeFor(it) }
                        preloaded = false
                        if (!background) preloadPreviews()
                    }
                    "VOICE_SERVER_UPDATE" -> app.calls.onVoiceServer(this, ev.data)
                    "MESSAGE_CREATE" -> msg?.let { onMessage(it) }
                    "MESSAGE_ACK" -> ev.data.idOf("channel_id")?.let { app.notifier.withdraw(it) }
                    "CALL_CREATE", "CALL_UPDATE", "CALL_DELETE" -> ev.data.idOf("channel_id")?.let { c ->
                        val ringing = ev.name != "CALL_DELETE" && store.calls[c]?.ringing?.contains(store.me.id) == true
                        app.notifier.call(this, c, ringing, ev.data)
                    }
                }
                for (c in list) changes.tryEmit(c)
                bump()
            }
        }
    }

    private fun onMessage(m: Message) {
        if (m.author.id == me()) {
            app.notifier.withdraw(m.channelId)
            return
        }
        val onScreen = viewing == m.channelId && windowActive
        if (onScreen) {
            // You're looking at it: read straight away.
            if (m.channelId !in keptUnread) ack(m.channelId)
            return
        }
        val kind = store.shouldNotify(m)
        if (kind != Notify.No) app.notifier.message(this, m, kind)
    }

    /** The token was refused: sign in again. */
    private fun tokenGone() {
        stop()
        app.onSignedOutByServer()
    }

    /** Ends the session here (the token stays). */
    fun stop() {
        gateway?.stop()
        gateway = null
        scope.launch {
            delay(1500)
            scope.cancel()
        }
    }

    /** Signs out: the server ends the session, then everything about the account goes from here. */
    suspend fun signOut() {
        runCatching { rest.logout() }
        stop()
    }

    /** The latest message of each conversation for the chat list, once per connection. */
    fun preloadPreviews() {
        if (preloaded || !store.ready) return
        preloaded = true
        val ids = store.privateList().take(100)
        if (ids.isEmpty()) return
        scope.launch {
            val map = runCatching { rest.preload(ids) }.getOrNull() ?: return@launch
            for ((c, m) in map) if (store.previews[c] == null || (store.previews[c]?.id ?: 0) < m.id) store.previews[c] = m
            emit(Change.Private)
        }
    }

    // ------------------------------------------------------------------ gateway commands

    fun send(op: Int, d: JsonElement) {
        gateway?.send(op, d)
    }

    /** Heartbeat now (the network came back or the phone woke up). */
    fun check() {
        gateway?.check()
    }

    /** Closes the Gateway while FluxCtrl is in the background without "Run in the background". */
    fun pause() {
        if (paused) return
        paused = true
        gateway?.stop()
        gateway = null
    }

    fun resume() {
        if (!paused) return
        paused = false
        connect()
    }

    /** Follows a server while one of its channels is on screen (typing, member list), as the web client does. */
    private fun subscribeFor(channel: Long) {
        val c = store.channels[channel] ?: return
        val guild = c.guildId ?: return
        // Threads show their parent's member list.
        val listChannel = if (c.isThread()) c.parentId ?: channel else channel
        send(14, Gateway.subscriptions(guild, listChannel, 1))
    }

    /** More of the member list (pages of 100). */
    fun memberListPages(channel: Long, pages: Int) {
        val guild = store.channels[channel]?.guildId ?: return
        send(14, Gateway.subscriptions(guild, channel, pages))
    }

    /** The channel on screen (null: none). Follows its community (typing, member list). */
    fun viewChannel(channel: Long?) {
        viewing = channel
        if (channel != null) {
            subscribeFor(channel)
            app.notifier.withdraw(channel)
        }
    }

    /** Channels marked unread by hand: the open chat doesn't mark them read again by itself; opening the chat anew does. */
    val keptUnread: MutableSet<Long> = java.util.Collections.synchronizedSet(HashSet())

    /** Marks a channel read up to its last message. */
    fun ack(channel: Long) {
        keptUnread.remove(channel)
        val last = store.markRead(channel)
        app.notifier.withdraw(channel)
        if (last == null) return
        scope.launch { runCatching { rest.ack(channel, last) } }
        emit(Change.Unread(channel))
    }

    /** Every channel of a community read (one request). */
    fun ackGuild(guild: Long) {
        val g = store.guilds[guild] ?: return
        val list = g.channels.filter { store.unread(it) || store.mentionCount(it) > 0 }.mapNotNull { c -> store.markRead(c)?.let { c to it } }
        list.forEach { (c, _) -> app.notifier.withdraw(c); emit(Change.Unread(c)) }
        scope.launch { runCatching { rest.ackBulk(list) } }
    }

    /** You're typing in [channel] (sent at most every 8 seconds). */
    fun typing(channel: Long) {
        if (!app.settings.settings.value.sendTyping) return
        val now = Snowflake.nowMs()
        if (now - (typingSent[channel] ?: 0) < 8_000) return
        typingSent[channel] = now
        scope.launch { runCatching { rest.typing(channel) } }
    }

    /** Sent a message: the next keystroke may announce typing again. */
    fun typingDone(channel: Long) {
        typingSent.remove(channel)
    }

    /** Asks for members not known yet (authors on screen), batched, at most once per server every 30 seconds. */
    fun wantMember(guild: Long, user: Long) {
        if (store.members.containsKey(guild to user) || (guild to user) in store.askedMembers) return
        store.askedMembers += guild to user
        val set = wantMembers.getOrPut(guild) { mutableSetOf() }
        set += user
        if (set.size == 1) scope.launch {
            delay(400)
            flushMembers(guild)
        }
    }

    private suspend fun flushMembers(guild: Long) {
        while (true) {
            val wait = 30_000 - (Snowflake.nowMs() - (op8At[guild] ?: 0))
            if (wait <= 0) break
            delay(wait + 50)
        }
        val ids = wantMembers.remove(guild)?.take(100) ?: return
        if (ids.isEmpty()) return
        op8At[guild] = Snowflake.nowMs()
        send(8, Gateway.requestMemberIds(guild, ids))
    }

    /** Members whose names start with [query] (mention suggestions), when allowed right now. */
    fun searchMembers(guild: Long, query: String) {
        val now = Snowflake.nowMs()
        if (now - (op8At[guild] ?: 0) < 30_000 || query.isEmpty()) return
        op8At[guild] = now
        send(8, Gateway.requestMembers(guild, query, Snowflake.nonce()))
    }

    /** Sets your status (online, idle, dnd, invisible): for this session and in your settings. Refused: the one from before is back, and [failed] gets why. */
    fun setStatus(status: String, failed: (Throwable) -> Unit) {
        val (was, wasSet) = store.status to store.settings.status
        fun show(now: String, set: String?) {
            store.status = now
            store.settings = store.settings.copy(status = set)
            send(3, Gateway.presence(now, store.settings.customStatus?.takeIf { it.active() }?.toJson()))
            emit(Change.Settings)
        }
        show(status, status)
        scope.launch {
            runCatching { rest.userSettings(jsonOf("status" to status)) }.onFailure {
                if (it is CancellationException) throw it   // signed out, or another account, while it was on its way
                // Not taken: the one from before again, unless it was changed once more meanwhile.
                if (store.settings.status == status) show(was, wasSet)
                failed(it)
            }
        }
    }

    /** Sets (or with null clears) your custom status. Refused: the one from before is back, and [failed] gets why. */
    fun setCustomStatus(custom: UserSettings.CustomStatus?, failed: (Throwable) -> Unit) {
        val was = store.settings.customStatus
        fun show(now: UserSettings.CustomStatus?): JsonElement {
            store.settings = store.settings.copy(customStatus = now)
            val json: JsonElement = now?.toJson() ?: JsonNull
            send(3, Gateway.presence(store.status, json))
            emit(Change.Settings)
            return json
        }
        val json = show(custom)
        scope.launch {
            runCatching { rest.userSettings(jsonOf("custom_status" to json)) }.onFailure {
                if (it is CancellationException) throw it   // signed out, or another account, while it was on its way
                if (store.settings.customStatus == custom) show(was)
                failed(it)
            }
        }
    }

    /** FluxCtrl was shown or hidden. */
    fun windowState(visible: Boolean) {
        windowActive = visible
        if (visible) {
            foreground()
            preloadPreviews()
            viewing?.let { if (it in keptUnread) app.notifier.withdraw(it) else ack(it) }
            return
        }
        // Messages of channels off screen go from memory.
        store.trimMessages(listOfNotNull(viewing))
    }

    /** Op 4: join or leave voice. */
    fun voiceState(guild: Long?, channel: Long?, connection: String?, mute: Boolean, video: Boolean, p2p: Boolean? = null) {
        send(4, Gateway.voiceState(guild, channel, connection, mute, video, p2p))
    }

    /** Applies a REST answer as if it came from the Gateway (sent messages, new DMs, notification settings). */
    fun applyLocal(name: String, data: JsonElement) {
        for (c in store.apply(name, data)) changes.tryEmit(c)
        bump()
    }

    /** Sends a message. It shows at once, greyed out until the server confirms it; one that didn't go is kept whole. */
    fun post(channel: Long, out: Unsent) {
        val nonce = Snowflake.nonce()
        store.addPending(Message(channelId = channel, guildId = store.channels[channel]?.guildId, author = store.me, content = out.text, nonce = JsonPrimitive(nonce), kind = if (out.reply != null) 19 else 0))
        emit(Change.Messages(channel, MsgChange.New(0)))
        scope.launch {
            runCatching { rest.send(channel, out.text, out.reply, out.files, emptyList(), out.silent, nonce) }
                .onSuccess { m -> m?.let { applyLocal("MESSAGE_CREATE", it.toJson()) } }
                .onFailure { if (store.keepUnsent(channel, nonce, out.copy(error = it))) emit(Change.Messages(channel, MsgChange.Many)) }
        }
    }
}
