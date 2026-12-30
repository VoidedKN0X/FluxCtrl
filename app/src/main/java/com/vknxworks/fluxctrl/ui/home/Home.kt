package com.vknxworks.fluxctrl.ui.home

import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.nav.DmsRoute
import com.vknxworks.fluxctrl.ui.nav.MentionsRoute
import com.vknxworks.fluxctrl.ui.nav.ServersRoute
import com.vknxworks.fluxctrl.ui.nav.rememberTabListState
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.ChannelType
import com.vknxworks.fluxctrl.data.flux.ConnState
import com.vknxworks.fluxctrl.data.flux.GuildEntry
import com.vknxworks.fluxctrl.data.flux.Markdown
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.channelIconUrl
import com.vknxworks.fluxctrl.data.flux.mentions
import com.vknxworks.fluxctrl.ui.CountBadge
import com.vknxworks.fluxctrl.ui.GuildIcon
import com.vknxworks.fluxctrl.ui.RemoteImage
import com.vknxworks.fluxctrl.ui.Times
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.components.CtrlSquareButton
import com.vknxworks.fluxctrl.ui.components.ErrorView
import com.vknxworks.fluxctrl.ui.components.ListRow
import com.vknxworks.fluxctrl.ui.components.LoadingView
import com.vknxworks.fluxctrl.ui.components.MenuSheet
import com.vknxworks.fluxctrl.ui.components.MessageView
import com.vknxworks.fluxctrl.ui.components.PillButton
import com.vknxworks.fluxctrl.ui.components.SheetAction
import com.vknxworks.fluxctrl.ui.components.TabTitle
import com.vknxworks.fluxctrl.ui.components.cardItem
import com.vknxworks.fluxctrl.ui.components.listPadding
import com.vknxworks.fluxctrl.ui.roleColor
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.FriendsRoute
import com.vknxworks.fluxctrl.ui.nav.GuildRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.NotifyChannelRoute
import com.vknxworks.fluxctrl.ui.nav.NotifyGuildRoute
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.pl
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import com.vknxworks.fluxctrl.ui.theme.glass
import com.vknxworks.fluxctrl.ui.tick
import kotlinx.coroutines.launch

/** "Connecting…" next to the wordmark while the Gateway isn't connected. */
@Composable
fun connLabel(s: Session?): String? {
    s ?: return null
    val st by s.conn.collectAsState()
    if (s.paused) return null
    return when (val v = st) {
        ConnState.Connected -> null
        ConnState.Connecting -> stringResource(R.string.connecting)
        is ConnState.Waiting -> stringResource(R.string.offline_retrying, v.secs.toInt())
        ConnState.AuthFailed -> stringResource(R.string.signed_out)
        ConnState.Stopped -> stringResource(R.string.disconnected)
    }
}

/** Folders opened (by folder ID), kept while FluxCtrl runs. */
private val openFolders = mutableStateListOf<Long>()

/** The Communities tab: your communities in your own order (folders), with unread (bold), mentions and mutes (dimmed). */
@Composable
fun ServersTab() {
    val s = session() ?: return
    s.tick()
    val nav = LocalNavigator.current
    val st = s.store
    var menu by remember { mutableStateOf<Long?>(null) }
    var joining by remember { mutableStateOf(false) }
    val entries = st.guildList()
    // Flattened: folders and (when open) their servers.
    val rows = buildList {
        for (e in entries) {
            when (e) {
                is GuildEntry.G -> add(e to false)
                is GuildEntry.Folder -> {
                    add(e to false)
                    if (e.id in openFolders) e.guilds.forEach { add(GuildEntry.G(it) to true) }
                }
            }
        }
    }
    LazyColumn(state = rememberTabListState(ServersRoute), modifier = Modifier.fillMaxSize(), contentPadding = listPadding(0)) {
        item {
            TabTitle(stringResource(R.string.tab_communities), Modifier.statusBarsPadding(), status = connLabel(s)) {
                CtrlSquareButton(Icons.Outlined.GroupAdd, stringResource(R.string.join_community), onClick = { joining = true })
            }
        }
        if (!st.ready) item { LoadingView() }
        else if (entries.isEmpty()) item { MessageView(Icons.Outlined.Groups, stringResource(R.string.no_communities), stringResource(R.string.no_communities_sub), actionLabel = stringResource(R.string.join_community), onAction = { joining = true }) }
        itemsIndexed(rows, key = { _, r -> (if (r.first is GuildEntry.Folder) "f" else "g") + when (val e = r.first) { is GuildEntry.G -> e.id; is GuildEntry.Folder -> e.id } }) { i, (e, inFolder) ->
            val m = Modifier.cardItem(i, rows.size)
            when (e) {
                is GuildEntry.G -> {
                    val g = st.guilds[e.id] ?: return@itemsIndexed
                    val (unread, mentions) = st.guildUnread(e.id)
                    val muted = st.guildMuted(e.id)
                    ListRow(
                        g.name, m.then(if (inFolder) Modifier.padding(start = 18.dp) else Modifier),
                        leading = { GuildIcon(g.id, g.name, g.icon, 44.dp) },
                        trailing = { CountBadge(mentions) },
                        bold = unread, dimmed = muted && !unread, divider = i > 0,
                        onLongClick = { menu = e.id },
                        onClick = { nav.navigate(GuildRoute(e.id)) },
                    )
                }
                is GuildEntry.Folder -> {
                    val names = e.guilds.mapNotNull { st.guilds[it]?.name }
                    val (unread, mentions) = e.guilds.map { st.guildUnread(it) }.fold(false to 0) { a, b -> (a.first || b.first) to (a.second + b.second) }
                    val open = e.id in openFolders
                    ListRow(
                        e.name ?: names.joinToString(", "), m,
                        subtitle = LocalContext.current.pl(e.guilds.size.toLong(), R.string.n_servers_one, R.string.n_servers_other),
                        leading = {
                            Box(Modifier.size(44.dp).clip(RoundedCornerShape(13.dp)).background(PulseColors.Tile), contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.Folder, null, Modifier.size(22.dp), tint = e.color?.takeIf { it != 0L }?.let { roleColor(it) } ?: CtrlColors.Text)
                            }
                        },
                        trailing = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CountBadge(mentions)
                                Icon(if (open) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore, null, tint = CtrlColors.Muted)
                            }
                        },
                        bold = unread, divider = i > 0,
                        onClick = { if (open) openFolders.remove(e.id) else openFolders.add(e.id) },
                    )
                }
            }
        }
    }
    menu?.let { g -> GuildMenu(s, g) { menu = null } }
    if (joining) JoinInvite(s, null) { joining = false }
    // An invite link opened from a message.
    val invite by OpenRequests.invite.collectAsState()
    invite?.let { code -> JoinInvite(s, code) { OpenRequests.invite.value = null } }
}

/** What a long press on a community offers: mark all read, notifications, an invite link, leave. */
@Composable
fun GuildMenu(s: Session, guild: Long, onDismiss: () -> Unit) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    var leaving by remember { mutableStateOf(false) }
    val name = s.store.guilds[guild]?.name.orEmpty()
    if (leaving) {
        ConfirmDialog(stringResource(R.string.leave_q, name), stringResource(R.string.leave_body), stringResource(R.string.leave), { leaving = false; onDismiss() }) {
            leaving = false
            onDismiss()
            s.scope.launch { runCatching { s.rest.leaveGuild(guild) }.onSuccess { ctx.toast(R.string.left_community) }.onFailure { ctx.toast(ctx.humanize(it)) } }
        }
        return
    }
    MenuSheet(name, onDismiss) {
        SheetAction(stringResource(R.string.mark_all_read), Icons.Outlined.Check, onClick = { s.ackGuild(guild); onDismiss() })
        SheetAction(stringResource(R.string.notification_settings), Icons.Outlined.NotificationsNone, onClick = { onDismiss(); nav.navigate(NotifyGuildRoute(guild)) })
        val first = s.store.sections(guild).flatMap { it.channels }.firstOrNull { it.hasMessages() && !it.isVoice() }
        if (first != null) SheetAction(stringResource(R.string.invite_people), Icons.Outlined.PersonAdd, onClick = {
            onDismiss()
            s.scope.launch {
                runCatching { s.rest.createInvite(first.id) }.onSuccess { code ->
                    if (code != null) copyText(ctx, "${s.ep.invite.ifEmpty { s.ep.webapp.ifEmpty { s.ep.origin } + "/invite" }}/$code")
                }.onFailure { ctx.toast(ctx.humanize(it)) }
            }
        })
        if (s.store.guilds[guild]?.ownerId != s.me()) SheetAction(stringResource(R.string.leave_community), Icons.Outlined.Logout, CtrlColors.Error, onClick = { leaving = true })
    }
}

/** One DM's picture: the person (with status) or the group's icon. */
@Composable
fun DmAvatar(s: Session, channel: Long, size: androidx.compose.ui.unit.Dp = 40.dp) {
    val st = s.store
    val ch = st.channels[channel] ?: return
    if (ch.kind == ChannelType.GROUP_DM) {
        val icon = ch.icon
        if (icon != null) RemoteImage(channelIconUrl(s.ep, channel, icon, 80), Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape), maxPx = 96)
        else Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(PulseColors.Tile), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Groups, null, Modifier.size(20.dp), tint = CtrlColors.Text) }
    } else {
        val u = ch.recipientIds.firstOrNull()?.let { st.user(it) }
        if (ch.kind == ChannelType.NOTES) Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(PulseColors.Tile), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.EditNote, null, Modifier.size(20.dp), tint = CtrlColors.Text) }
        else if (u != null) UserAvatar(u, size, st.statusOf(u.id))
        else Box(Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape).background(PulseColors.Tile), contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Person, null, tint = CtrlColors.Text) }
    }
}

/** The Chats tab: direct messages and groups, newest first, pinned ones on top, with the latest message or "typing…". */
@Composable
fun DmsTab() {
    val s = session() ?: return
    s.tick()
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val st = s.store
    var menu by remember { mutableStateOf<Long?>(null) }
    var newChat by remember { mutableStateOf(false) }
    val ids = st.privateList()
    LaunchedEffect(st.ready) { s.preloadPreviews() }
    LazyColumn(state = rememberTabListState(DmsRoute), modifier = Modifier.fillMaxSize(), contentPadding = listPadding(0)) {
        item {
            TabTitle(stringResource(R.string.tab_chats), Modifier.statusBarsPadding(), status = connLabel(s)) {
                CtrlSquareButton(Icons.Outlined.People, stringResource(R.string.friends), onClick = { nav.navigate(FriendsRoute) })
                CtrlSquareButton(Icons.Outlined.Edit, stringResource(R.string.new_message_title), onClick = { newChat = true })
            }
        }
        if (!st.ready) item { LoadingView() }
        else if (ids.isEmpty()) item { MessageView(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.no_messages), stringResource(R.string.no_messages_sub)) }
        itemsIndexed(ids, key = { _, id -> id }) { i, id ->
            val ch = st.channels[id] ?: return@itemsIndexed
            val typing = st.typingIn(id)
            val last = st.previews[id]?.takeIf { it.id == ch.lastMessageId } ?: st.messages[id]?.list?.lastOrNull { it.id != 0L }
            val sub = when {
                typing.isNotEmpty() -> stringResource(R.string.typing_short)
                last != null -> {
                    val text = summary(ctx, s, last)
                    if (last.author.id == s.me()) stringResource(R.string.you_said, text) else if (ch.kind == ChannelType.GROUP_DM) "${st.displayName(null, last.author.id)}: $text" else text
                }
                ch.kind == ChannelType.GROUP_DM -> ctx.pl(ch.recipientIds.size + 1L, R.string.n_members_one, R.string.n_members_other)
                else -> ch.recipientIds.firstOrNull()?.let { u -> st.presence(u)?.let { p -> p.customStatus()?.state } }
            }
            val muted = st.channelMuted(id)
            ListRow(
                st.channelName(id), Modifier.cardItem(i, ids.size),
                subtitle = sub,
                leading = { DmAvatar(s, id) },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (id in st.pinnedDms) Icon(Icons.Outlined.PushPin, stringResource(R.string.pinned), Modifier.size(16.dp), tint = CtrlColors.Muted)
                        CountBadge(st.mentionCount(id))
                    }
                },
                bold = st.unread(id) && !muted, dimmed = muted, divider = i > 0,
                onLongClick = { menu = id },
                onClick = { nav.navigate(ChatRoute(id)) },
            )
        }
    }
    menu?.let { c -> DmMenu(s, c) { menu = null } }
    if (newChat) NewChatSheet(s) { newChat = false }
}

/** A one-line summary of a message for lists and notifications ("📷 Photo", "Sticker"…), as on Linux. */
fun summary(ctx: android.content.Context, s: Session, m: Message): String {
    val guild = m.guildId ?: s.store.channels[m.channelId]?.guildId
    val text = Markdown.plain(Markdown.parse(m.content), s.store.names(guild)).replace('\n', ' ')
    if (text.isNotBlank()) return text
    m.attachments.firstOrNull()?.let { a ->
        val what = ctx.getString(if (a.isImage()) R.string.photo else if (a.isVideo()) R.string.video else if (a.isAudio()) R.string.audio else R.string.file)
        return if (m.attachments.size > 1) ctx.getString(R.string.and_n_more, what, m.attachments.size - 1) else what
    }
    if (m.stickerItems.isNotEmpty()) return ctx.getString(R.string.sticker)
    m.embeds.firstOrNull()?.let { return it.title ?: it.url ?: ctx.getString(R.string.link) }
    return ""
}

@Composable
private fun DmMenu(s: Session, channel: Long, onDismiss: () -> Unit) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val other = s.store.channels[channel]?.takeIf { it.kind == ChannelType.DM }?.recipientIds?.firstOrNull()
    val pinned = channel in s.store.pinnedDms
    MenuSheet(s.store.channelName(channel), onDismiss) {
        SheetAction(stringResource(R.string.mark_as_read), Icons.Outlined.Check, onClick = { s.ack(channel); onDismiss() })
        SheetAction(stringResource(if (pinned) R.string.unpin_from_top else R.string.pin_to_top), Icons.Outlined.PushPin, onClick = {
            onDismiss()
            s.scope.launch { runCatching { s.rest.pinDm(channel, !pinned) }.onFailure { ctx.toast(ctx.humanize(it)) } }
        })
        SheetAction(stringResource(R.string.notification_settings), Icons.Outlined.NotificationsNone, onClick = { onDismiss(); nav.navigate(NotifyChannelRoute(channel)) })
        if (other != null) SheetAction(stringResource(R.string.profile), Icons.Outlined.Person, onClick = { onDismiss(); nav.navigate(ProfileRoute(other)) })
    }
}

/** A found message as a compact card: where, who, when, what (Mentions, pins, search). */
@Composable
fun MessageCard(s: Session, m: Message, showPlace: Boolean, modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val st = s.store
    val h24 = ctx.container.settings.settings.collectAsState().value.clock24h
    val guild = m.guildId ?: st.channels[m.channelId]?.guildId
    Column(
        modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 5.dp).glass(RoundedCornerShape(22.dp))
            .clickable { nav.navigate(ChatRoute(m.channelId, m.id)) }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (showPlace) {
            val place = if (guild != null) "#${st.channelName(m.channelId)} · ${st.guilds[guild]?.name.orEmpty()}" else st.channelName(m.channelId)
            Text(place, style = MaterialTheme.typography.labelMedium, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(m.author, 28.dp)
            Spacer(Modifier.width(8.dp))
            Text(st.displayName(guild, m.author.id), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), maxLines = textLines(1), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            Spacer(Modifier.width(8.dp))
            Text(Times.message(ctx, m.timeMs(), h24), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
        }
        var text = Markdown.plain(Markdown.parse(m.content), st.names(guild))
        if (text.isBlank() && m.attachments.isNotEmpty()) text = m.attachments.joinToString(", ") { it.filename }
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = textLines(6), overflow = TextOverflow.Ellipsis)
    }
}

/** The Inbox tab: where you were mentioned in your communities, and your saved messages. */
@Composable
fun MentionsTab() {
    val s = session() ?: return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val list = remember { mutableStateListOf<Message>() }
    var saved by rememberSaveable { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun load() {
        loading = true
        error = null
        val which = saved
        scope.launch {
            runCatching { if (which) s.rest.savedMessages() else s.rest.mentions() }
                .onSuccess { msgs ->
                    if (which != saved) return@onSuccess
                    list.clear()
                    list.addAll(msgs)
                }
                .onFailure { error = ctx.humanize(it) }
            loading = false
        }
    }
    // Loads on each visit (mentions come and go).
    LaunchedEffect(saved) { load() }
    LazyColumn(state = rememberTabListState(MentionsRoute), modifier = Modifier.fillMaxSize(), contentPadding = listPadding(0)) {
        item {
            TabTitle(stringResource(R.string.tab_inbox), Modifier.statusBarsPadding(), status = connLabel(s)) {
                CtrlSquareButton(Icons.Outlined.Refresh, stringResource(R.string.refresh), onClick = { load() })
            }
        }
        item { Chips(listOf(false to stringResource(R.string.mentions), true to stringResource(R.string.saved)), saved) { saved = it } }
        when {
            error != null && list.isEmpty() -> item { ErrorView(error!!) { load() } }
            loading && list.isEmpty() -> item { LoadingView() }
            list.isEmpty() && saved -> item { MessageView(Icons.Outlined.BookmarkBorder, stringResource(R.string.no_saved), stringResource(R.string.no_saved_sub)) }
            list.isEmpty() -> item { MessageView(Icons.Outlined.AlternateEmail, stringResource(R.string.no_mentions), stringResource(R.string.no_mentions_sub)) }
        }
        itemsIndexed(list, key = { _, m -> m.id }) { _, m -> MessageCard(s, m, true) }
        item { Spacer(Modifier.height(8.dp)) }
    }
}
