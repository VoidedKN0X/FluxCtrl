package com.vknxworks.fluxctrl.ui.screens

import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.Channel
import com.vknxworks.fluxctrl.data.flux.ListItem
import com.vknxworks.fluxctrl.data.flux.Markdown
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.Perms
import com.vknxworks.fluxctrl.data.flux.Pin
import com.vknxworks.fluxctrl.data.flux.Snowflake
import com.vknxworks.fluxctrl.data.flux.SearchPage
import com.vknxworks.fluxctrl.data.flux.ThreadPage
import com.vknxworks.fluxctrl.data.flux.decode
import com.vknxworks.fluxctrl.data.flux.newPost
import com.vknxworks.fluxctrl.data.flux.openDm
import com.vknxworks.fluxctrl.data.flux.pins
import com.vknxworks.fluxctrl.data.flux.search
import com.vknxworks.fluxctrl.data.flux.threads
import com.vknxworks.fluxctrl.ui.Chip
import com.vknxworks.fluxctrl.ui.Times
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.components.CtrlBottomSheet
import com.vknxworks.fluxctrl.ui.components.CtrlSquareButton
import com.vknxworks.fluxctrl.ui.components.CtrlTextField
import com.vknxworks.fluxctrl.ui.components.ErrorView
import com.vknxworks.fluxctrl.ui.components.ListRow
import com.vknxworks.fluxctrl.ui.components.LoadingView
import com.vknxworks.fluxctrl.ui.components.MessageView
import com.vknxworks.fluxctrl.ui.components.PillButton
import com.vknxworks.fluxctrl.ui.components.ScreenTopBar
import com.vknxworks.fluxctrl.ui.components.SectionLabel
import com.vknxworks.fluxctrl.ui.components.cardItem
import com.vknxworks.fluxctrl.ui.roleColor
import com.vknxworks.fluxctrl.ui.home.MessageCard
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.NotifyChannelRoute
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.pl
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.statusName
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import com.vknxworks.fluxctrl.ui.theme.glass
import com.vknxworks.fluxctrl.ui.tick
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState

/** Chips to pick one of (Active/Archived, Whole server/This channel). */
@Composable
fun <T> Chips(options: List<Pair<T, String>>, selected: T, modifier: Modifier = Modifier, onPick: (T) -> Unit) {
    // Chips that don't fit beside each other go to the next line; in a Row the last ones got no room at all.
    FlowRow(modifier.padding(horizontal = Gutter, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((v, label) in options) {
            val sel = v == selected
            Text(
                label, style = MaterialTheme.typography.labelLarge, color = if (sel) CtrlColors.OnAccent else CtrlColors.Text,
                modifier = Modifier.clip(RoundedCornerShape(16.dp)).background(if (sel) CtrlColors.Accent else PulseColors.Tile).clickable { onPick(v) }.padding(horizontal = 14.dp, vertical = 7.dp),
            )
        }
    }
}

/** A forum post (or thread) as a card: title, tags, first message, how many messages, when. */
@Composable
private fun PostCard(s: Session, forum: Channel?, th: Channel, first: Message?) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    Column(
        Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 5.dp).glass(RoundedCornerShape(22.dp))
            .clickable {
                s.store.channels.getOrPut(th.id) { th }
                nav.navigate(ChatRoute(th.id))
            }.padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        val unread = s.store.unread(th.id)
        Text(th.name.orEmpty(), style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (unread) FontWeight.Bold else FontWeight.SemiBold))
        if (forum != null) {
            val tags = th.appliedTags.mapNotNull { t -> forum.availableTags.firstOrNull { it.id == t } }.map { "${it.emojiName.orEmpty()} ${it.name}".trim() }
            if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { tags.forEach { Chip(it) } }
        }
        if (first != null) Row(verticalAlignment = Alignment.CenterVertically) {
            UserAvatar(first.author, 22.dp)
            Spacer(Modifier.width(8.dp))
            val text = Markdown.plain(Markdown.parse(first.content), s.store.names(th.guildId))
            Text(text.ifEmpty { first.author.displayName() }, style = MaterialTheme.typography.bodyMedium, maxLines = textLines(3), overflow = TextOverflow.Ellipsis)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(ctx.pl(th.messageCount.toLong(), R.string.n_messages_one, R.string.n_messages_other), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
            th.lastMessageId?.let { Text(Times.relative(ctx, Snowflake.timeMs(it)), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted) }
            if (th.threadMetadata?.archived == true) Chip(stringResource(R.string.archived))
        }
    }
}

/** Forum and media channels (their posts) or ([threads]) a text channel's threads, active and archived. */
@Composable
fun ForumScreen(channel: Long, threads: Boolean) {
    val s = session() ?: return
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val forum = s.store.channels[channel]
    val isForum = !threads
    var archived by remember { mutableStateOf(false) }
    var page by remember { mutableStateOf<ThreadPage?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var newPost by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(archived, reload) {
        page = null
        error = null
        val got = runCatching { s.rest.threads(channel, archived, 0) }
        // Active or archived chosen meanwhile: that load goes on, this one ends without a message.
        currentCoroutineContext().ensureActive()
        got.onSuccess { page = it }.onFailure { error = ctx.humanize(it) }
    }
    DisposableEffectView(s, channel)
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(if (isForum) s.store.channelName(channel) else stringResource(R.string.threads)) {
            if (isForum) {
                CtrlSquareButton(Icons.Outlined.NotificationsNone, stringResource(R.string.notification_settings), onClick = { nav.navigate(NotifyChannelRoute(channel)) })
                if (s.store.canSend(channel) || s.store.can(channel, Perms.SEND_MESSAGES)) CtrlSquareButton(Icons.Outlined.Add, stringResource(R.string.new_post), onClick = { newPost = true })
            }
        }
        Chips(listOf(false to stringResource(R.string.active), true to stringResource(R.string.archived)), archived) { archived = it }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            val p = page
            when {
                error != null -> item { ErrorView(error!!) { reload++ } }
                p == null -> item { LoadingView() }
                else -> {
                    // Joined active threads known from the Gateway, too.
                    val list = if (!archived) p.threads + s.store.threadsOf(channel).filter { t -> p.threads.none { it.id == t.id } } else p.threads
                    if (list.isEmpty()) item { MessageView(Icons.Outlined.AccountTree, stringResource(if (isForum) R.string.no_posts else R.string.no_threads)) }
                    items(list, key = { it.id }) { th -> PostCard(s, forum, th, p.firstMessages.firstOrNull { it.channelId == th.id }) }
                }
            }
        }
    }
    if (newPost) NewPostSheet(s, channel) { newPost = false }
}

@Composable
private fun DisposableEffectView(s: Session, channel: Long) {
    LaunchedEffect(channel) { s.viewChannel(channel) }
}

/** Writing a new forum post: a title, the first message and tags. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewPostSheet(s: Session, forum: Long, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val tags = s.store.channels[forum]?.availableTags ?: emptyList()
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<Long>() }
    var busy by remember { mutableStateOf(false) }
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.new_post), style = MaterialTheme.typography.titleLarge)
            CtrlTextField(title, { title = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.title)) }, singleLine = true)
            CtrlTextField(text, { text = it }, Modifier.fillMaxWidth().height(140.dp), placeholder = { Text(stringResource(R.string.message)) })
            if (tags.isNotEmpty()) {
                SectionLabel(stringResource(R.string.tags))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (t in tags) {
                        val sel = t.id in chosen
                        Text(
                            "${t.emojiName.orEmpty()} ${t.name}".trim(), style = MaterialTheme.typography.labelLarge, color = if (sel) CtrlColors.OnAccent else CtrlColors.Text,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(if (sel) CtrlColors.Accent else PulseColors.Tile).clickable { if (sel) chosen.remove(t.id) else chosen.add(t.id) }.padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
            PillButton(stringResource(R.string.post), {
                if (title.isBlank() || text.isBlank()) {
                    ctx.toast(R.string.post_needs)
                    return@PillButton
                }
                busy = true
                s.scope.launch {
                    runCatching { s.rest.newPost(forum, title, text) }.onSuccess { j ->
                        decode<Channel>(j)?.let { th ->
                            s.store.channels[th.id] = th
                            onDismiss()
                            nav.navigate(ChatRoute(th.id))
                        }
                    }.onFailure { busy = false; ctx.toast(ctx.humanize(it)) }
                }
            }, Modifier.fillMaxWidth(), icon = Icons.AutoMirrored.Outlined.Send, enabled = !busy)
        }
    }
}

/** A channel's member list, as the Gateway sends it (hoisted roles, online, offline); more loads as you scroll. */
@Composable
fun MembersScreen(channel: Long) {
    val s = session() ?: return
    s.tick()
    val nav = LocalNavigator.current
    val st = s.store
    val guild = st.channels[channel]?.guildId ?: return
    val listChannel = st.channels[channel]?.takeIf { it.isThread() }?.parentId ?: channel
    var pages by remember { mutableIntStateOf(1) }
    LaunchedEffect(pages) { s.memberListPages(listChannel, pages) }
    val state = rememberLazyListState()
    val nearEnd by remember { derivedStateOf { val i = state.layoutInfo; i.totalItemsCount > 0 && (i.visibleItemsInfo.lastOrNull()?.index ?: 0) > i.totalItemsCount - 10 } }
    LaunchedEffect(nearEnd) {
        val total = st.memberList?.memberCount ?: 0
        if (nearEnd && pages * 100 < total && pages < 10) pages++
    }
    val items = st.memberList?.takeIf { it.guild == guild }?.items?.filterNotNull() ?: emptyList()
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.members))
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), state = state, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            if (items.isEmpty()) item { LoadingView() }
            itemsIndexed(items, key = { i, it -> if (it is ListItem.Group) "g${it.id}$i" else "m${(it as ListItem.MemberItem).user}" }) { _, it ->
                when (it) {
                    is ListItem.Group -> {
                        val name = when (it.id) {
                            "online" -> stringResource(R.string.status_online)
                            "offline" -> stringResource(R.string.status_offline)
                            else -> it.id.toLongOrNull()?.let { r -> st.role(guild, r)?.name } ?: it.id
                        }
                        SectionLabel(stringResource(R.string.group_count, name, it.count), Modifier.padding(start = Gutter + 16.dp, top = 14.dp, bottom = 6.dp))
                    }
                    is ListItem.MemberItem -> {
                        val user = st.user(it.user) ?: return@itemsIndexed
                        val status = st.statusOf(it.user)
                        val sub = st.presence(it.user)?.let { p -> p.customStatus()?.state ?: p.activity()?.name }
                        val colour = st.memberColour(guild, it.user)
                        ListRow(
                            st.displayName(guild, it.user), Modifier.padding(horizontal = Gutter),
                            subtitle = sub, leading = { UserAvatar(user, 36.dp, status) },
                            trailing = if (user.bot) ({ Chip(stringResource(R.string.tag_app), CtrlColors.Accent, CtrlColors.OnAccent) }) else null,
                            dimmed = status == "offline", titleColor = if (colour != 0L) roleColor(colour) else CtrlColors.Text,
                            onClick = { nav.navigate(ProfileRoute(it.user, guild)) },
                        )
                    }
                }
            }
        }
    }
}

/** A channel's pinned messages, newest pin first; tap one to see it in the channel. */
@Composable
fun PinsScreen(channel: Long) {
    val s = session() ?: return
    val ctx = LocalContext.current
    var list by remember { mutableStateOf<List<Pin>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(reload) { runCatching { s.rest.pins(channel) }.onSuccess { list = it }.onFailure { error = ctx.humanize(it) } }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.pinned_messages))
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            val l = list
            when {
                error != null -> item { ErrorView(error!!) { error = null; reload++ } }
                l == null -> item { LoadingView() }
                l.isEmpty() -> item { MessageView(Icons.Outlined.PushPin, stringResource(R.string.no_pins)) }
                else -> items(l, key = { it.message.id }) { MessageCard(s, it.message, false) }
            }
        }
    }
}

/**
 * Searching messages, as on Linux: in this channel (or, switched, the whole community; from a direct message, all your
 * conversations and communities), with filters for pictures, files and links, as far as the server's search allows;
 * more loads as you scroll. Tap a result to see it in its channel.
 */
@Composable
fun SearchScreen(channel: Long) {
    val s = session() ?: return
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val scope = rememberCoroutineScope()
    val guild = s.store.channels[channel]?.guildId
    var q by remember { mutableStateOf("") }
    var wide by remember { mutableStateOf(false) }
    var has by remember { mutableStateOf("") }
    val results = remember { mutableStateListOf<Message>() }
    var total by remember { mutableStateOf<Long?>(null) }
    var pageN by remember { mutableIntStateOf(1) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    fun go(more: Boolean) {
        if (q.isBlank() && has.isEmpty() || busy) return
        busy = true
        error = null
        if (!more) {
            pageN = 1
            results.clear()
            total = null
        }
        val everywhere = wide && guild == null
        val ch = if (wide) null else channel
        scope.launch {
            runCatching { s.rest.search(guild, ch, everywhere, q.trim(), has.ifEmpty { null }, pageN) }.onSuccess { p ->
                if (p.indexing) error = texts.getString(R.string.still_indexing) else {
                    results.addAll(p.messages.filter { m -> results.none { it.id == m.id } })
                    total = p.total
                    pageN++
                }
            }.onFailure { error = ctx.humanize(it) }
            busy = false
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.search))
        CtrlTextField(
            q, { q = it }, Modifier.fillMaxWidth().padding(horizontal = Gutter),
            placeholder = { Text(stringResource(R.string.search_messages)) }, leadingIcon = { androidx.compose.material3.Icon(Icons.Outlined.Search, null) },
            singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { go(false) }),
        )
        Chips(listOf("" to stringResource(R.string.everything), "image" to stringResource(R.string.pictures), "file" to stringResource(R.string.files), "link" to stringResource(R.string.links)), has) { has = it; go(false) }
        Chips(listOf(false to stringResource(if (guild != null) R.string.this_channel else R.string.this_chat), true to stringResource(if (guild != null) R.string.whole_community else R.string.everywhere)), wide) { wide = it; go(false) }
        val list = androidx.compose.foundation.lazy.rememberLazyListState()
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), state = list, contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            val t = total
            when {
                error != null && results.isEmpty() -> item { MessageView(Icons.Outlined.Search, stringResource(R.string.couldnt_search), error) }
                busy && results.isEmpty() -> item { LoadingView() }
                t != null && results.isEmpty() -> item { MessageView(Icons.Outlined.Search, stringResource(R.string.nothing_found), null) }
                t != null -> {
                    item { SectionLabel(ctx.pl(t, R.string.n_results_one, R.string.n_results_other), Modifier.padding(start = Gutter + 16.dp, top = 8.dp, bottom = 4.dp)) }
                    items(results, key = { it.id }) { MessageCard(s, it, true) }
                    if (results.size < t) item {
                        LaunchedEffect(results.size) { go(true) }
                        LoadingView()
                    }
                }
            }
        }
    }
}

/** The direct message with [user] (opened on the server when there's none yet). */
suspend fun openDm(s: Session, ctx: android.content.Context, user: Long): Long? {
    val st = s.store
    st.private.firstOrNull { st.channels[it]?.let { c -> c.kind == 1 && c.recipientIds == listOf(user) } == true }?.let { return it }
    return runCatching { s.rest.openDm(user) }.fold({ j ->
        s.applyLocal("CHANNEL_CREATE", j)
        decode<Channel>(j)?.id
    }, {
        ctx.toast(ctx.humanize(it))
        null
    })
}
