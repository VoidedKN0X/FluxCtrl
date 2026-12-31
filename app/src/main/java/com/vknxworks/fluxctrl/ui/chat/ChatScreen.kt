package com.vknxworks.fluxctrl.ui.chat

import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.common.rememberOnScreen
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.Around
import com.vknxworks.fluxctrl.data.flux.ChannelType
import com.vknxworks.fluxctrl.data.flux.Emoji
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.channel
import com.vknxworks.fluxctrl.data.flux.decode
import com.vknxworks.fluxctrl.data.flux.messages
import com.vknxworks.fluxctrl.ui.Times
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.channelIcon
import com.vknxworks.fluxctrl.ui.components.ConfirmDialog
import com.vknxworks.fluxctrl.ui.components.CtrlSquareButton
import com.vknxworks.fluxctrl.ui.components.ErrorView
import com.vknxworks.fluxctrl.ui.components.LoadingView
import com.vknxworks.fluxctrl.ui.components.MenuSheet
import com.vknxworks.fluxctrl.ui.components.MessageView
import com.vknxworks.fluxctrl.ui.components.PillButton
import com.vknxworks.fluxctrl.ui.components.SheetAction
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.nav.ForumRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.MembersRoute
import com.vknxworks.fluxctrl.ui.nav.NotifyChannelRoute
import com.vknxworks.fluxctrl.ui.nav.PinsRoute
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.nav.SearchRoute
import com.vknxworks.fluxctrl.ui.pl
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.statusName
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import com.vknxworks.fluxctrl.ui.tick
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.launch

/** What's being written per channel, kept while FluxCtrl runs (leaving a chat for a profile keeps your draft). */
private val drafts = HashMap<Long, ComposerState>()

/** Age-restricted channels confirmed in this session. */
private val nsfwOk = HashSet<Long>()

private sealed interface Row_ {
    val key: String

    data class Msg(val m: Message, val grouped: Boolean) : Row_ {
        override val key = if (m.id != 0L) "m${m.id}" else "p${m.nonceStr()}"
    }

    data class Day(val label: String, val at: Long) : Row_ {
        override val key = "d$at"
    }

    data object New : Row_ {
        override val key = "new"
    }
}

/**
 * A channel, DM or thread: its messages (older ones load as you scroll up), day lines and a "new" line where your unread
 * messages start, who's typing, and the composer. Opens at the latest messages, or around one message (from a reply,
 * a mention, a pin or a search), with a button back to the present. Reading here marks the channel read on the server.
 */
@Composable
fun ChatScreen(channel: Long, around: Long) {
    val signedIn = session()
    // Before everything that can leave this page unfinished: when Android ended the app behind its file page, the
    // answer also comes when the channel can't be loaded, and an empty file mustn't stay.
    val saveFile = rememberSaveFile(signedIn)
    val s = signedIn ?: return
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val st = s.store
    val tick = s.tick()
    val ch = st.channels[channel]
    // A thread or DM not in memory yet (search results, links): ask the server about it.
    if (ch == null) {
        LaunchedEffect(channel) {
            runCatching { s.rest.channel(channel) }.onSuccess { j ->
                val c = decode<com.vknxworks.fluxctrl.data.flux.Channel>(j)
                if (c != null && c.isPrivate()) s.applyLocal("CHANNEL_CREATE", j) else if (c != null) {
                    st.channels[c.id] = c
                    s.emit(com.vknxworks.fluxctrl.data.flux.Change.ChannelC(c.id))
                }
            }.onFailure {
                ctx.toast(ctx.humanize(it))
                nav.back()
            }
        }
        Column(Modifier.fillMaxSize().statusBarsPadding()) { LoadingView() }
        return
    }
    if (ch.isThreadOnly()) {
        LaunchedEffect(channel) {
            nav.back()
            nav.navigate(ForumRoute(channel))
        }
        return
    }
    var nsfwConfirmed by remember { mutableStateOf(!ch.nsfw || channel in nsfwOk) }
    if (!nsfwConfirmed) {
        ConfirmDialog(stringResource(R.string.nsfw_title), stringResource(R.string.nsfw_body), stringResource(R.string.continue_), { nav.back() }) {
            nsfwOk += channel
            nsfwConfirmed = true
        }
        return
    }
    val guild = ch.guildId
    val scope = rememberCoroutineScope()
    val state = remember(channel) { drafts.getOrPut(channel) { ComposerState(channel) } }
    val list = rememberLazyListState()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val older = remember(scope) { OlderLoad(scope) }
    var highlight by remember { mutableStateOf<Long?>(null) }
    var newAfter by remember(channel) { mutableStateOf(if (st.unread(channel)) st.lastRead(channel) else null) }
    var actions by remember { mutableStateOf<Message?>(null) }
    var pending by remember { mutableStateOf<Message?>(null) }
    var reactTo by remember { mutableStateOf<Message?>(null) }
    var who by remember { mutableStateOf<Pair<Message, Emoji>?>(null) }
    var info by remember { mutableStateOf(false) }
    var typingTick by remember { mutableIntStateOf(0) }

    // The channel on screen: subscriptions, acks, notifications.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(channel, owner) {
        s.viewChannel(channel)
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) s.viewChannel(channel) }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            if (s.viewing == channel) s.viewChannel(null)
        }
    }

    suspend fun scrollTo(id: Long, rows: () -> List<Row_>) {
        val i = rows().indexOfFirst { it is Row_.Msg && it.m.id == id }
        if (i >= 0) {
            list.scrollToItem(i, -300)
            highlight = id
            delay(2500)
            if (highlight == id) highlight = null
        }
    }

    // Rows newest first (the list runs bottom up).
    val messages = remember(tick, channel) { st.messages[channel]?.list?.toList() ?: emptyList() }
    val rows: List<Row_> = remember(messages, newAfter) {
        val out = mutableListOf<Row_>()
        var prev: Message? = null
        val me = s.me()
        for (m in messages) {
            if (m.id == 0L) {
                out += Row_.Msg(m, false)
                continue
            }
            var grouped = prev != null && groupsWith(prev, m)
            if (prev == null || !Times.sameDay(prev.timeMs(), m.timeMs())) {
                out += Row_.Day(Times.day(ctx, m.timeMs()), m.id)
                grouped = false
            }
            val n = newAfter
            if (n != null && m.id > n && prev != null && prev.id <= n && m.author.id != me) {
                out += Row_.New
                grouped = false
            }
            out += Row_.Msg(m, grouped)
            prev = m
        }
        out.reversed()
    }

    fun load(at: Long?) {
        val cm = st.messages[channel]
        val have = if (at == null) cm != null && cm.atLatest && cm.list.isNotEmpty() else cm?.list?.any { it.id == at } == true
        if (have) {
            scope.launch {
                if (at != null) scrollTo(at) { rows } else {
                    list.scrollToItem(0)
                    if (channel !in s.keptUnread) s.ack(channel)
                }
            }
            return
        }
        loading = true
        error = null
        scope.launch {
            runCatching { s.rest.messages(channel, if (at != null) Around.At(at) else Around.Latest, 50) }
                .onSuccess { got ->
                    val latest = at == null || got.firstOrNull()?.id == st.channels[channel]?.lastMessageId
                    st.addMessages(channel, got, latest, false, 50)
                    s.emit(com.vknxworks.fluxctrl.data.flux.Change.Messages(channel, com.vknxworks.fluxctrl.data.flux.MsgChange.Many))
                    loading = false
                    if (latest && channel !in s.keptUnread) s.ack(channel)
                    if (at != null) {
                        delay(100)
                        scrollTo(at) { rows }
                    } else list.scrollToItem(0)
                }
                .onFailure {
                    loading = false
                    error = ctx.humanize(it)
                }
        }
    }

    /** Sending from an older window: back to the present first. */
    fun toPresent() {
        if (st.messages[channel]?.atLatest != true) {
            newAfter = null
            load(null)
        }
        scope.launch { list.scrollToItem(0) }
    }

    var opened by rememberSaveable(channel, around) { mutableStateOf(false) }   // still true after the phone was turned
    LaunchedEffect(channel, around) {
        if (!opened) s.keptUnread -= channel   // opened anew: from here on it is read as always
        opened = true
        load(around.takeIf { it != 0L })
    }

    // Reconnected after a long break (the messages were dropped): fetch what was missed.
    LaunchedEffect(tick) {
        if (!loading && error == null && st.ready && st.messages[channel]?.loaded != true) load(null)
    }

    // Older messages as you scroll up; read when you're at the newest.
    val nearTop by remember { derivedStateOf { val info = list.layoutInfo; info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 6 } }
    val atBottom by remember { derivedStateOf { list.firstVisibleItemIndex == 0 && list.firstVisibleItemScrollOffset < 80 } }
    LaunchedEffect(nearTop, tick) {
        val cm = st.messages[channel] ?: return@LaunchedEffect
        val first = cm.list.firstOrNull { it.id != 0L } ?: return@LaunchedEffect
        if (!nearTop || !cm.moreBefore || loading) return@LaunchedEffect
        // In the page's own scope: a new message that comes in meanwhile doesn't call the load off.
        older.start {
            val got = runCatching { s.rest.messages(channel, Around.Before(first.id), 50) }
            currentCoroutineContext().ensureActive()
            // Another part of the channel was opened meanwhile: these don't belong before its messages.
            val now = st.messages[channel]
            if (now?.list?.firstOrNull { it.id != 0L }?.id != first.id) return@start
            got.onSuccess { list ->
                if (list.isEmpty()) now.moreBefore = false else st.addMessages(channel, list, false, true, 50)
                s.emit(com.vknxworks.fluxctrl.data.flux.Change.Messages(channel, com.vknxworks.fluxctrl.data.flux.MsgChange.Many))
            }.onFailure { ctx.toast(ctx.humanize(it)) }
        }
    }
    val atLatest = st.messages[channel]?.atLatest == true
    LaunchedEffect(atBottom, atLatest, tick) {
        // Read by something else, such as a message of your own: "Mark unread" is over.
        if (!st.unread(channel)) s.keptUnread -= channel
        else if (atBottom && atLatest && channel !in s.keptUnread) s.ack(channel)
    }
    // New messages keep the list at the bottom while you're there.
    var lastNewest by remember { mutableStateOf(rows.firstOrNull()?.key) }
    LaunchedEffect(rows.firstOrNull()?.key) {
        val newest = rows.firstOrNull()
        if (newest?.key != lastNewest) {
            val mine = newest is Row_.Msg && newest.m.author.id == s.me()
            if (atBottom || mine) list.scrollToItem(0)
            lastNewest = newest?.key
        }
    }
    // Typing names expire after 10 seconds.
    val onScreen = rememberOnScreen()
    LaunchedEffect(channel) {
        while (true) {
            delay(2000)
            onScreen()
            typingTick++
        }
    }

    val hooks = remember(channel) {
        ChatHooks(
            onLongPress = { m -> if (m.id == 0L) pending = m else actions = m },
            saveFile = saveFile,
            pickReaction = { m -> reactTo = m },
            whoReacted = { m, e -> who = m to e },
        )
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        // The header: #name or the person (with their status), and the topic. Its room goes to the message while the keyboard is open on a phone on its side.
        if (keyboardOnItsSide()) Spacer(Modifier.statusBarsPadding()) else {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = nav::back)
                Spacer(Modifier.width(10.dp))
                Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable { info = true }.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ch.kind == ChannelType.DM) {
                        ch.recipientIds.firstOrNull()?.let { st.user(it) }?.let { UserAvatar(it, 30.dp, st.statusOf(it.id)) }
                    } else if (!ch.isPrivate()) Icon(channelIcon(ch), null, Modifier.size(20.dp), tint = CtrlColors.Muted)
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(st.channelName(channel), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold), maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                        val sub = when {
                            !ch.topic.isNullOrEmpty() -> com.vknxworks.fluxctrl.data.flux.Markdown.plain(com.vknxworks.fluxctrl.data.flux.Markdown.parse(ch.topic), st.names(guild))
                            ch.kind == ChannelType.DM -> ch.recipientIds.firstOrNull()?.let { ctx.statusName(st.statusOf(it)) }
                            ch.kind == ChannelType.GROUP_DM -> ctx.pl(ch.recipientIds.size + 1L, R.string.n_members_one, R.string.n_members_other)
                            else -> null
                        }
                        if (sub != null) Text(sub.replace('\n', ' '), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                    }
                }
                Spacer(Modifier.width(8.dp))
                // Calls: direct messages, groups and voice channels (when the server has voice).
                if (s.ep.voice && (ch.isPrivate() && ch.kind != ChannelType.NOTES || ch.kind == ChannelType.VOICE)) {
                    val inCall = ctx.container.calls.activeIn(channel)
                    CtrlSquareButton(Icons.Outlined.Call, stringResource(if (inCall) R.string.back_to_call else R.string.call), onClick = { ctx.container.calls.join(s, channel) })
                    Spacer(Modifier.width(8.dp))
                } else if (guild != null) {
                    CtrlSquareButton(Icons.Outlined.Groups, stringResource(R.string.members), onClick = { nav.navigate(MembersRoute(channel)) })
                    Spacer(Modifier.width(8.dp))
                }
                CtrlSquareButton(Icons.Outlined.Search, stringResource(R.string.search), onClick = { nav.navigate(SearchRoute(channel)) })
            }
            HorizontalDivider(color = CtrlColors.Outline)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                error != null && messages.isEmpty() -> ErrorView(error!!) { load(around.takeIf { it != 0L }) }
                loading && messages.isEmpty() -> LoadingView(Modifier.align(Alignment.Center))
                else -> androidx.compose.runtime.CompositionLocalProvider(LocalChatHooks provides hooks) {
                    LazyColumn(Modifier.fillMaxSize(), state = list, reverseLayout = true, contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 8.dp)) {
                        items(rows, key = { it.key }, contentType = { it::class }) { r ->
                            when (r) {
                                is Row_.Msg -> MessageItem(s, r.m, guild, r.grouped, highlight == r.m.id, r.m.nonceStr()?.takeIf { r.m.id == 0L }?.let { st.unsent[it]?.error })
                                is Row_.Day -> DayLine(r.label, false)
                                Row_.New -> DayLine(stringResource(R.string.new_line), true)
                            }
                        }
                        val cm = st.messages[channel]
                        // Not before the messages are drawn: alone for a moment, the list would stay with it, at the top of the chat.
                        if (cm != null && !cm.moreBefore && !loading && (rows.isNotEmpty() || cm.list.isEmpty())) item(key = "start") {
                            MessageView(com.vknxworks.fluxctrl.ui.channelIcon(ch), stringResource(R.string.start_of, st.channelName(channel)), modifier = Modifier.heightIn(max = 320.dp))
                        } else if (older.running) item(key = "older") { LoadingView() }
                    }
                }
            }
            val showJump = !atLatest || list.firstVisibleItemIndex > 25
            if (showJump && messages.isNotEmpty()) PillButton(
                stringResource(R.string.jump_to_present),
                {
                    newAfter = null
                    load(null)
                },
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp),
            )
        }
        // Who's typing.
        val typingNames = remember(tick, typingTick) { st.typingIn(channel).map { st.displayName(guild, it) } }
        if (typingNames.isNotEmpty()) {
            Text(
                when (typingNames.size) {
                    1 -> stringResource(R.string.typing_one, typingNames[0])
                    2 -> stringResource(R.string.typing_two, typingNames[0], typingNames[1])
                    3 -> stringResource(R.string.typing_three, typingNames[0], typingNames[1], typingNames[2])
                    else -> stringResource(R.string.typing_many)
                },
                style = MaterialTheme.typography.labelMedium, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 2.dp),
            )
        }
        Box(Modifier.navigationBarsPadding()) {
            if (hasComposer(ch.kind)) Composer(s, state) { toPresent() }
        }
    }

    actions?.let { m -> MessageActions(s, m, state, saveFile, onPickReaction = { reactTo = m }) { actions = null } }
    pending?.let { m ->
        if (m.nonceStr()?.let { st.unsent.containsKey(it) } == true) PendingMenu(s, m, onSent = { toPresent() }, onDismiss = { pending = null }) else pending = null
    }
    reactTo?.let { m ->
        EmojiPickerSheet(s, channel, withStickers = false, onDismiss = { reactTo = null }) { p ->
            reactTo = null
            if (p is Picked.E) {
                val mine = st.message(channel, m.id)?.reactions?.any { it.me && it.emoji.same(p.emoji) } == true
                toggleReaction(s, ctx, channel, m.id, p.emoji, !mine)
            }
        }
    }
    who?.let { (m, e) -> WhoReacted(s, m, e) { who = null } }
    if (info) InfoSheet(s, channel) { info = false }
}

@Composable
private fun DayLine(text: String, new: Boolean) {
    val color = if (new) CtrlColors.Error else CtrlColors.Muted
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = 0.5f))
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, modifier = Modifier.padding(horizontal = 10.dp))
        HorizontalDivider(Modifier.weight(1f), color = color.copy(alpha = 0.5f))
    }
}

/** The channel's details: topic, and what you can open or do from here. */
@Composable
private fun InfoSheet(s: Session, channel: Long, onDismiss: () -> Unit) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val st = s.store
    val ch = st.channels[channel] ?: return
    var adding by remember { mutableStateOf(false) }
    var leaving by remember { mutableStateOf(false) }
    if (adding) {
        PeoplePicker(s, stringResource(R.string.add_people), exclude = ch.recipientIds.toSet() + s.me(), onDismiss = { adding = false; onDismiss() }) { picked ->
            adding = false
            onDismiss()
            s.scope.launch { for (u in picked) runCatching { s.rest.addRecipient(channel, u) }.onFailure { ctx.toast(ctx.humanize(it)) } }
        }
        return
    }
    if (leaving) {
        ConfirmDialog(stringResource(if (ch.kind == ChannelType.GROUP_DM) R.string.leave_group_q else R.string.close_dm_q), stringResource(R.string.leave_group_body), stringResource(if (ch.kind == ChannelType.GROUP_DM) R.string.leave else R.string.close), { leaving = false; onDismiss() }) {
            leaving = false
            onDismiss()
            s.scope.launch { runCatching { s.rest.closeChannel(channel) }.onSuccess { nav.back() }.onFailure { ctx.toast(ctx.humanize(it)) } }
        }
        return
    }
    MenuSheet(st.channelName(channel), onDismiss) {
        ch.topic?.takeIf { it.isNotEmpty() }?.let { t ->
            Box(Modifier.fillMaxWidth().padding(16.dp)) { RichText(t, s, ch.guildId, style = MaterialTheme.typography.bodyMedium) }
        }
        fun go(r: Any) {
            onDismiss()
            nav.navigate(r)
        }
        if (s.ep.voice && (ch.isPrivate() && ch.kind != ChannelType.NOTES || ch.kind == ChannelType.VOICE)) {
            SheetAction(stringResource(if (ch.kind == ChannelType.VOICE) R.string.join_voice else R.string.call), Icons.Outlined.Call, onClick = { onDismiss(); ctx.container.calls.join(s, channel) })
        }
        if (ch.guildId != null) SheetAction(stringResource(R.string.members), Icons.Outlined.Groups, onClick = { go(MembersRoute(channel)) })
        else if (ch.kind == ChannelType.DM) ch.recipientIds.firstOrNull()?.let { u -> SheetAction(stringResource(R.string.profile), Icons.Outlined.Person, onClick = { go(ProfileRoute(u)) }) }
        SheetAction(stringResource(R.string.pinned_messages), Icons.Outlined.PushPin, onClick = { go(PinsRoute(channel)) })
        SheetAction(stringResource(R.string.search), Icons.Outlined.Search, onClick = { go(SearchRoute(channel)) })
        if (ch.kind == ChannelType.TEXT || ch.kind == ChannelType.ANNOUNCEMENT) SheetAction(stringResource(R.string.threads), Icons.Outlined.AccountTree, onClick = { go(ForumRoute(channel, true)) })
        if (ch.isThread()) {
            SheetAction(stringResource(R.string.leave_thread), Icons.Outlined.Logout, onClick = {
                onDismiss()
                s.scope.launch { runCatching { s.rest.joinThread(channel, false) }.onSuccess { ctx.toast(R.string.left_thread) }.onFailure { ctx.toast(ctx.humanize(it)) } }
            })
        }
        if (ch.guildId != null && !ch.isThread()) SheetAction(stringResource(R.string.invite_people), Icons.Outlined.PersonAdd, onClick = {
            onDismiss()
            s.scope.launch {
                runCatching { s.rest.createInvite(channel) }.onSuccess { code ->
                    if (code != null) copyText(ctx, "${s.ep.invite.ifEmpty { s.ep.webapp.ifEmpty { s.ep.origin } + "/invite" }}/$code")
                }.onFailure { ctx.toast(ctx.humanize(it)) }
            }
        })
        if (ch.kind == ChannelType.GROUP_DM) SheetAction(stringResource(R.string.add_people), Icons.Outlined.PersonAdd, onClick = { adding = true })
        SheetAction(stringResource(R.string.notification_settings), Icons.Outlined.NotificationsNone, onClick = { go(NotifyChannelRoute(channel)) })
        if (ch.kind == ChannelType.GROUP_DM || ch.kind == ChannelType.DM) SheetAction(stringResource(if (ch.kind == ChannelType.GROUP_DM) R.string.leave_group else R.string.close_dm), Icons.Outlined.Logout, CtrlColors.Error, onClick = { leaving = true })
        val notes = buildList {
            if (ch.kind == ChannelType.GROUP_DM) add(texts.getString(R.string.members_list, ch.recipientIds.joinToString(", ") { st.displayName(null, it) }))
            if (st.calls.containsKey(channel) || st.voiceMembers(channel).isNotEmpty()) add(texts.getString(R.string.call_going_on_names, st.voiceMembers(channel).joinToString(", ") { st.displayName(ch.guildId, it.userId) }))
        }
        for (n in notes) Text(n, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(16.dp))
    }
}
