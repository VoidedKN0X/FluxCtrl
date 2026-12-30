package com.vknxworks.fluxctrl.ui.screens

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container
import kotlinx.coroutines.launch

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.MicOff
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.HeadsetOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.Channel
import com.vknxworks.fluxctrl.data.flux.ChannelType
import com.vknxworks.fluxctrl.ui.Chip
import com.vknxworks.fluxctrl.ui.CountBadge
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.channelIcon
import com.vknxworks.fluxctrl.ui.components.CtrlSquareButton
import com.vknxworks.fluxctrl.ui.components.ListRow
import com.vknxworks.fluxctrl.ui.components.MenuSheet
import com.vknxworks.fluxctrl.ui.components.MessageView
import com.vknxworks.fluxctrl.ui.components.PillButton
import com.vknxworks.fluxctrl.ui.components.ScreenTopBar
import com.vknxworks.fluxctrl.ui.components.SheetAction
import com.vknxworks.fluxctrl.ui.components.CtrlBottomSheet
import com.vknxworks.fluxctrl.ui.copyText
import com.vknxworks.fluxctrl.ui.home.GuildMenu
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.ForumRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.NotifyChannelRoute
import com.vknxworks.fluxctrl.ui.nav.NotifyGuildRoute
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.theme.glass
import com.vknxworks.fluxctrl.ui.tick

/** Categories closed (by ID), kept while FluxCtrl runs. */
private val closedCategories = mutableStateListOf<Long>()

/**
 * A community's channel list, as Fluxer shows it: channels without a category, then each category (open or closed),
 * text and announcement channels, forums, link channels, voice channels with who's in them, and active threads under
 * their channel (stages are hidden, as Fluxer advises for clients without them).
 * Unread channels are bold, muted ones dimmed, mentions counted; channels you can't see aren't there.
 */
@Composable
fun GuildScreen(guild: Long) {
    val s = session() ?: return
    s.tick()
    val nav = LocalNavigator.current
    val st = s.store
    val g = st.guilds[guild]
    var menu by remember { mutableStateOf(false) }
    var channelMenu by remember { mutableStateOf<Long?>(null) }
    var voice by remember { mutableStateOf<Long?>(null) }
    val ctx = LocalContext.current
    fun open(ch: Channel) = when (ch.kind) {
        ChannelType.FORUM, ChannelType.MEDIA -> nav.navigate(ForumRoute(ch.id))
        ChannelType.LINK -> ch.url?.let { openUrl(ctx, it) } ?: Unit
        ChannelType.VOICE, ChannelType.STAGE -> voice = ch.id
        else -> nav.navigate(ChatRoute(ch.id))
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(g?.name.orEmpty()) {
            CtrlSquareButton(Icons.Outlined.NotificationsNone, stringResource(R.string.notification_settings), onClick = { nav.navigate(NotifyGuildRoute(guild)) })
            CtrlSquareButton(Icons.Outlined.MoreVert, stringResource(R.string.more), onClick = { menu = true })
        }
        val sections = st.sections(guild)
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            g?.description?.takeIf { it.isNotEmpty() }?.let { d ->
                item { Text(d, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.padding(horizontal = Gutter, vertical = 6.dp)) }
            }
            if (sections.isEmpty()) item { MessageView(Icons.Outlined.Tag, stringResource(R.string.no_channels)) }
            for (sec in sections) {
                item(key = "sec-${sec.category?.id ?: 0}") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 6.dp).glass(RoundedCornerShape(24.dp))) {
                        val cat = sec.category
                        val closed = cat != null && cat.id in closedCategories
                        if (cat != null) {
                            Row(
                                Modifier.fillMaxWidth().clickable { if (closed) closedCategories.remove(cat.id) else closedCategories.add(cat.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(if (closed) Icons.Outlined.ChevronRight else Icons.Outlined.ExpandMore, null, Modifier.size(18.dp), tint = CtrlColors.Muted)
                                Spacer(Modifier.width(6.dp))
                                Text(cat.name.orEmpty().uppercase(), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (!closed) {
                            for (ch in sec.channels) {
                                ChannelRow(s, ch, false, onOpen = { open(ch) }, onMenu = { channelMenu = ch.id })
                                if (!ch.isThreadOnly()) for (th in st.threadsOf(ch.id).take(5)) ChannelRow(s, th, true, onOpen = { open(th) }, onMenu = { channelMenu = th.id })
                            }
                        }
                    }
                }
            }
        }
    }
    if (menu) GuildMenu(s, guild) { menu = false }
    channelMenu?.let { ChannelMenu(s, it) { channelMenu = null } }
    voice?.let { VoiceSheet(s, it) { voice = null } }
}

@Composable
private fun ChannelRow(s: Session, ch: Channel, indent: Boolean, onOpen: () -> Unit, onMenu: () -> Unit) {
    val st = s.store
    val muted = st.muted(ch.id)
    val unread = when {
        ch.isThreadOnly() -> st.unread(ch.id) && !muted
        ch.isVoice() -> false
        else -> st.unread(ch.id) && !muted && st.notifyLevel(ch.id) != 2
    }
    Column {
        ListRow(
            ch.name.orEmpty(),
            if (indent) Modifier.padding(start = 26.dp) else Modifier,
            leading = { Icon(channelIcon(ch), null, Modifier.size(20.dp), tint = if (unread) CtrlColors.Text else CtrlColors.Muted) },
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (ch.nsfw) Chip(stringResource(R.string.nsfw_tag))
                    Spacer(Modifier.width(6.dp))
                    CountBadge(st.mentionCount(ch.id))
                }
            },
            bold = unread, dimmed = muted,
            onLongClick = onMenu,
            onClick = onOpen,
        )
        if (ch.isVoice()) for (v in st.voiceMembers(ch.id)) {
            Row(Modifier.fillMaxWidth().padding(start = 52.dp, end = 16.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                st.user(v.userId)?.let { UserAvatar(it, 22.dp) }
                Spacer(Modifier.width(8.dp))
                Text(st.displayName(ch.guildId, v.userId), style = MaterialTheme.typography.bodyMedium, maxLines = textLines(1), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                if (v.selfDeaf) Icon(Icons.Outlined.HeadsetOff, null, Modifier.size(16.dp), tint = CtrlColors.Muted)
                else if (v.selfMute) Icon(Icons.Outlined.MicOff, null, Modifier.size(16.dp), tint = CtrlColors.Muted)
            }
        }
    }
}

/** A long press on a channel: mark read, notification settings, threads, link. */
@Composable
fun ChannelMenu(s: Session, channel: Long, onDismiss: () -> Unit) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val ch = s.store.channels[channel]
    MenuSheet("#${s.store.channelName(channel)}", onDismiss) {
        SheetAction(stringResource(R.string.mark_as_read), Icons.Outlined.Check, onClick = { s.ack(channel); onDismiss() })
        SheetAction(stringResource(R.string.notification_settings), Icons.Outlined.NotificationsNone, onClick = { onDismiss(); nav.navigate(NotifyChannelRoute(channel)) })
        if (ch?.kind == ChannelType.TEXT || ch?.kind == ChannelType.ANNOUNCEMENT) {
            SheetAction(stringResource(R.string.threads), Icons.Outlined.AccountTree, onClick = { onDismiss(); nav.navigate(ForumRoute(channel, threads = true)) })
        }
        SheetAction(stringResource(R.string.copy_link), Icons.Outlined.ContentCopy, onClick = {
            onDismiss()
            copyText(ctx, "${s.ep.webapp.ifEmpty { s.ep.origin }}/channels/${ch?.guildId?.toString() ?: "@me"}/$channel")
        })
    }
}

/** Voice channels: who's there, join the call, or open the channel's text chat. */
@Composable
private fun VoiceSheet(s: Session, channel: Long, onDismiss: () -> Unit) {
    val nav = LocalNavigator.current
    val st = s.store
    val g = st.channels[channel]?.guildId
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).navigationBarsPadding().padding(bottom = 20.dp)) {
            Text(st.channelName(channel), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.size(10.dp))

            val members = st.voiceMembers(channel)
            if (members.isEmpty()) Text(stringResource(R.string.nobody_here), style = MaterialTheme.typography.bodyMedium)
            for (v in members) Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                st.user(v.userId)?.let { UserAvatar(it, 32.dp) }
                Spacer(Modifier.width(10.dp))
                Text(st.displayName(g, v.userId), style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.size(16.dp))
            val ctx = LocalContext.current
            if (s.ep.voice) {
                CtrlButton(stringResource(if (ctx.container.calls.activeIn(channel)) R.string.back_to_call else R.string.join_voice), { onDismiss(); ctx.container.calls.join(s, channel) }, Modifier.fillMaxWidth(), icon = Icons.Outlined.Call)
                Spacer(Modifier.size(10.dp))
            }
            PillButton(stringResource(R.string.open_text_chat), { onDismiss(); nav.navigate(ChatRoute(channel)) }, Modifier.align(Alignment.CenterHorizontally))
        }
    }
}

