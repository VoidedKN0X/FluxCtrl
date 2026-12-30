package com.vknxworks.fluxctrl.ui.chat

import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.data.flux.ApiError
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.media.MediaPlayer
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.Reply
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.AddReaction
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forward
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Login
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.Poll
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Star
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.Attachment
import com.vknxworks.fluxctrl.data.flux.Embed
import com.vknxworks.fluxctrl.data.flux.Emoji
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.MessageFlags
import com.vknxworks.fluxctrl.data.flux.Snowflake
import com.vknxworks.fluxctrl.data.flux.arr
import com.vknxworks.fluxctrl.data.flux.bool
import com.vknxworks.fluxctrl.data.flux.emojiUrl
import com.vknxworks.fluxctrl.data.flux.get
import com.vknxworks.fluxctrl.data.flux.jsonOf
import com.vknxworks.fluxctrl.data.flux.long
import com.vknxworks.fluxctrl.data.flux.parseTimeMs
import com.vknxworks.fluxctrl.data.flux.previewUrl
import com.vknxworks.fluxctrl.data.flux.react
import com.vknxworks.fluxctrl.data.flux.stickerUrl
import com.vknxworks.fluxctrl.data.flux.str
import com.vknxworks.fluxctrl.data.flux.videoThumbUrl
import com.vknxworks.fluxctrl.data.flux.vote
import com.vknxworks.fluxctrl.ui.Chip
import com.vknxworks.fluxctrl.ui.RemoteImage
import com.vknxworks.fluxctrl.ui.Times
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.autoLoad
import com.vknxworks.fluxctrl.ui.components.ChoiceSheet
import com.vknxworks.fluxctrl.ui.roleColor
import com.vknxworks.fluxctrl.ui.linkTarget
import com.vknxworks.fluxctrl.ui.fileSize
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.nav.ViewerRoute
import com.vknxworks.fluxctrl.ui.openUrl
import com.vknxworks.fluxctrl.ui.pl
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.launch

/** What a chat screen offers its messages: long-press actions, saving files, reacting. */
class ChatHooks(
    val onLongPress: (Message) -> Unit,
    val saveFile: (url: String, name: String) -> Unit,
    val pickReaction: (Message) -> Unit,
    val whoReacted: (Message, Emoji) -> Unit,
)

val LocalChatHooks = compositionLocalOf<ChatHooks?> { null }

/** Grouped under the previous message: same author, within 7 minutes, not a reply. */
fun groupsWith(prev: Message, m: Message): Boolean = prev.author.id == m.author.id && prev.isRegular() && m.isRegular() && m.kind != 19 &&
    m.interactionMetadata == null && m.timeMs() - prev.timeMs() < 7 * 60 * 1000 && prev.webhookId == m.webhookId

/**
 * One message on screen: the author (picture, name in their role colour, bot tag, time), what it replies to or which
 * command it answers, the text, pictures, videos, voice messages and files, link previews and bot embeds, stickers,
 * polls, buttons and menus, reactions and the thread started from it; system messages as one line. [grouped]: under
 * the previous one's header. [failed]: it didn't go (why).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageItem(s: Session, m: Message, guild: Long?, grouped: Boolean, highlight: Boolean = false, failed: Throwable? = null) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val hooks = LocalChatHooks.current
    val prefs = ctx.container.settings.settings.collectAsState().value
    val st = s.store
    if (SystemLine(s, m, guild, prefs.clock24h)) return
    val me = s.me()
    val mentioned = m.author.id != me && st.mentionsMe(m)
    val bg = when {
        highlight -> CtrlColors.Accent.copy(alpha = 0.22f)
        mentioned -> Color(0xFFF0B232).copy(alpha = 0.10f)
        else -> Color.Transparent
    }
    fun profile() {
        if (m.webhookId == null) nav.navigate(ProfileRoute(m.author.id, guild ?: 0))
    }
    // Also for the name and the picture: their touch area reaches over the first line of the message.
    fun menu() {
        hooks?.onLongPress?.invoke(m)
    }
    Row(
        Modifier.fillMaxWidth().background(bg)
            .combinedClickable(onClick = {}, onLongClick = ::menu)
            .padding(start = 14.dp, end = 14.dp, top = if (grouped) 1.dp else 8.dp, bottom = 1.dp)
            .alpha(if (m.id == 0L) 0.55f else 1f),
    ) {
        if (!prefs.compact) {
            if (grouped) Spacer(Modifier.width(40.dp))
            else Box(Modifier.clip(CircleShape).combinedClickable(onLongClick = ::menu) { profile() }) { UserAvatar(m.author, 40.dp) }
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            ReplyLine(s, m, guild)
            if (!grouped || prefs.compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val name = if (m.webhookId != null) m.author.displayName() else st.displayName(guild, m.author.id)
                    val colour = guild?.let { g ->
                        if (m.webhookId == null) s.wantMember(g, m.author.id)
                        st.memberColour(g, m.author.id)
                    } ?: 0L
                    Text(
                        name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = if (colour != 0L) roleColor(colour) else CtrlColors.Text, maxLines = textLines(1), overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false).combinedClickable(onLongClick = ::menu) { profile() },
                    )
                    if (m.author.bot || m.webhookId != null) {
                        Spacer(Modifier.width(6.dp))
                        Chip(stringResource(if (m.webhookId != null && !m.author.bot) R.string.tag_webhook else R.string.tag_app), CtrlColors.Accent, CtrlColors.OnAccent)
                    }
                    Spacer(Modifier.width(8.dp))
                    if (m.id != 0L) Text(Times.message(ctx, m.timeMs(), prefs.clock24h), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                }
            }
            Content(s, m, guild)
            if (failed != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.ErrorOutline, null, Modifier.size(16.dp), tint = CtrlColors.Error)
                    Spacer(Modifier.width(6.dp))
                    Text(if (failed is ApiError.NoAnswer) stringResource(R.string.maybe_sent) else stringResource(R.string.not_sent, ctx.humanize(failed)), style = MaterialTheme.typography.bodySmall, color = CtrlColors.Error)
                }
            }
        }
    }
}

/** System messages as one line; false for normal ones. */
@Composable
private fun SystemLine(s: Session, m: Message, guild: Long?, h24: Boolean): Boolean {
    if (m.kind in listOf(0, 19, 20, 21, 23)) return false
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val who = s.store.displayName(guild, m.author.id)
    val (icon, text) = when (m.kind) {
        1 -> Icons.Outlined.PersonAdd to texts.getString(R.string.sys_added, who, m.mentions.firstOrNull()?.displayName().orEmpty())
        2 -> Icons.Outlined.Logout to texts.getString(R.string.sys_left, who)
        3 -> {
            val ended = m.call?.get("ended_timestamp")?.let { it !is kotlinx.serialization.json.JsonNull } == true
            Icons.Outlined.Call to texts.getString(if (ended) R.string.sys_call else R.string.sys_call_join, who)
        }
        4 -> Icons.Outlined.Edit to texts.getString(R.string.sys_name, who, m.content)
        5 -> Icons.Outlined.Image to texts.getString(R.string.sys_icon, who)
        6 -> Icons.Outlined.PushPin to texts.getString(R.string.sys_pinned, who)
        7 -> Icons.Outlined.Login to texts.getString(R.string.sys_joined, who)
        8, 9, 10, 11 -> Icons.Outlined.Star to texts.getString(R.string.sys_boost, who)
        12 -> Icons.Outlined.Link to texts.getString(R.string.sys_follow, who, m.content)
        18 -> Icons.Outlined.AccountTree to texts.getString(R.string.sys_thread, who, m.content)
        24 -> Icons.Outlined.WarningAmber to texts.getString(R.string.sys_automod)
        46 -> Icons.Outlined.Poll to texts.getString(R.string.sys_poll_ended)
        else -> Icons.Outlined.Info to texts.getString(R.string.sys_unknown)
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, null, Modifier.size(16.dp), tint = CtrlColors.Muted)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(Times.message(ctx, m.timeMs(), h24), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
    }
    return true
}

/** The line above a reply: who and what it answers (tap to go there). */
@Composable
private fun ReplyLine(s: Session, m: Message, guild: Long?) {
    val r = m.messageReference?.takeIf { it.kind == 0 && m.kind == 19 } ?: return
    val nav = LocalNavigator.current
    val texts = LocalResources.current
    val orig = m.referencedMessage
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).clickable { r.messageId?.let { nav.navigate(ChatRoute(r.channelId ?: m.channelId, it)) } }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Outlined.Reply, null, Modifier.size(14.dp), tint = CtrlColors.Muted)
        Spacer(Modifier.width(6.dp))
        if (orig != null) {
            UserAvatar(orig.author, 16.dp)
            Spacer(Modifier.width(4.dp))
            Text("@" + s.store.displayName(guild, orig.author.id), style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold), color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(6.dp))
            var text = com.vknxworks.fluxctrl.data.flux.Markdown.plain(com.vknxworks.fluxctrl.data.flux.Markdown.parse(orig.content), s.store.names(guild))
            if (text.isBlank()) text = texts.getString(if (orig.attachments.isEmpty()) R.string.click_to_see else R.string.attachment)
            Text(text.replace('\n', ' '), style = MaterialTheme.typography.labelMedium, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
        } else {
            Text(stringResource(R.string.original_deleted), style = MaterialTheme.typography.labelMedium, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The message's own content: text, media, embeds, stickers, poll, reactions, thread. */
@Composable
private fun ColumnScope.Content(s: Session, m: Message, guild: Long?) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val prefs = ctx.container.settings.settings.collectAsState().value
    if (m.flags and MessageFlags.LOADING != 0L) Text(stringResource(R.string.thinking), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
    if (m.content.isNotEmpty()) RichText(m.content, s, guild)
    if (m.editedTimestamp != null) Text(stringResource(R.string.edited), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
    for (snap in m.messageSnapshots) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(CtrlColors.Muted.copy(alpha = 0.6f)))
            Spacer(Modifier.width(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Forward, null, Modifier.size(14.dp), tint = CtrlColors.Muted)
                    Spacer(Modifier.width(4.dp))
                    Text(stringResource(R.string.forwarded), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
                }
                if (snap.message.content.isNotEmpty()) RichText(snap.message.content, s, guild)
                Attachments(s, m, snap.message.attachments, snapshot = true)
            }
        }
    }
    Attachments(s, m, m.attachments, snapshot = false)
    if (m.flags and MessageFlags.SUPPRESS_EMBEDS == 0L) {
        m.embeds.forEachIndexed { i, e ->
            if (prefs.embeds || e.kind == "rich") EmbedView(s, m, e, i, guild)
        }
    }
    for (st in m.stickerItems) {
        if (st.formatType == 3) Chip(stringResource(R.string.sticker_named, st.name))
        else AnimatedOrStill(stickerUrl(s.ep, st), Modifier.size(140.dp), animated = st.formatType == 4 && prefs.autoplayGifs)
    }
    PollView(s, m)
    Reactions(s, m)
    m.thread?.let { th ->
        // The number goes under the name when both don't fit beside each other.
        FlowRow(
            Modifier.clip(RoundedCornerShape(10.dp)).background(PulseColors.Tile).clickable {
                if (!s.store.channels.containsKey(th.id)) s.store.channels[th.id] = th
                nav.navigate(ChatRoute(th.id))
            }.padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.AccountTree, null, Modifier.size(16.dp), tint = CtrlColors.Text)
                Spacer(Modifier.width(6.dp))
                Text(th.name.orEmpty(), style = MaterialTheme.typography.labelLarge, maxLines = textLines(1), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
            Text(ctx.pl(th.messageCount.toLong(), R.string.n_messages_one, R.string.n_messages_other), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
        }
    }
    if (m.flags and MessageFlags.EPHEMERAL != 0L) Text(stringResource(R.string.only_you), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
}

/** Fits [w]×[h] in [maxW]×[maxH] (never bigger than the picture). */
private fun fit(w: Int?, h: Int?, maxW: Int, maxH: Int): Pair<Int, Int> {
    if (w == null || h == null || w == 0 || h == 0) return maxW to maxW * 3 / 4
    val sc = minOf(maxW.toFloat() / w, maxH.toFloat() / h, 1f)
    return maxOf((w * sc).toInt(), 40) to maxOf((h * sc).toInt(), 40)
}

/**
 * A picture that loads by itself (or on tap with "Load pictures: on tap"); spoilers stay blurred until tapped; tap to
 * view it full screen.
 */
@Composable
fun Picture(url: String, w: Int?, h: Int?, maxW: Int, maxH: Int, spoiler: Boolean, badge: String? = null, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    val reveal = ctx.container.settings.settings.collectAsState().value.revealSpoilers
    val (pw, ph) = fit(w, h, maxW, maxH)
    var hidden by remember(url) { mutableStateOf(spoiler && !reveal) }
    var load by remember(url) { mutableStateOf(autoLoad(ctx)) }
    Box(Modifier.size(pw.dp, ph.dp).clip(RoundedCornerShape(12.dp)).background(PulseColors.Tile).clickable {
        when {
            !load -> load = true
            hidden -> hidden = false
            else -> onOpen()
        }
    }) {
        if (load) RemoteImage(url, Modifier.size(pw.dp, ph.dp).then(if (hidden) Modifier.blur(24.dp) else Modifier), maxPx = 900)
        if (hidden || !load) Box(Modifier.align(Alignment.Center)) { Chip(stringResource(if (hidden) R.string.spoiler else R.string.tap_to_load)) }
        if (badge != null) Box(Modifier.align(Alignment.TopStart).padding(6.dp)) { Chip(badge) }
    }
}

/** A sticker or GIF that plays when it's animated (and GIFs play by themselves), else the still picture. */
@Composable
fun AnimatedOrStill(url: String, modifier: Modifier, animated: Boolean) {
    if (!animated) {
        RemoteImage(url, modifier, contentScale = ContentScale.Fit, maxPx = 320, placeholder = Color.Transparent)
        return
    }
    val c = LocalContext.current.container
    var drawable by remember(url) { mutableStateOf<android.graphics.drawable.Drawable?>(null) }
    LaunchedEffect(url) {
        val f = c.images.file(url) ?: return@LaunchedEffect
        drawable = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(f)) }.getOrNull()
        }
    }
    val d = drawable
    if (d == null) RemoteImage(url, modifier, contentScale = ContentScale.Fit, maxPx = 320, placeholder = Color.Transparent)
    else androidx.compose.ui.viewinterop.AndroidView(
        factory = { android.widget.ImageView(it).apply { scaleType = android.widget.ImageView.ScaleType.FIT_CENTER } },
        update = { v ->
            v.setImageDrawable(d)
            (d as? android.graphics.drawable.AnimatedImageDrawable)?.start()
        },
        modifier = modifier,
    )
}

@Composable
private fun Attachments(s: Session, m: Message, list: List<Attachment>, snapshot: Boolean) {
    val nav = LocalNavigator.current
    val hooks = LocalChatHooks.current
    list.forEachIndexed { i, a ->
        val open = { if (!snapshot) nav.navigate(ViewerRoute(m.channelId, m.id, i)) else nav.navigate(ViewerRoute(url = a.url)) }
        when {
            a.isImage() -> {
                val (pw, ph) = fit(a.width, a.height, 600, 600)
                Picture(previewUrl(a.proxyUrl, pw, ph), a.width, a.height, 250, 300, a.isSpoiler(), onOpen = open)
            }
            a.isVideo() -> Box {
                Picture(videoThumbUrl(a.proxyUrl), a.width, a.height, 250, 300, a.isSpoiler(), onOpen = open)
                Icon(Icons.Outlined.PlayArrow, null, Modifier.align(Alignment.Center).size(44.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.5f)).padding(6.dp), tint = Color.White)
            }
            a.isAudio() -> AudioPlayer(s, a)
            else -> FileChip(a) { hooks?.saveFile?.invoke(a.url, a.filename) }
        }
    }
}

@Composable
private fun FileChip(a: Attachment, onSave: () -> Unit) {
    Row(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(12.dp)).background(PulseColors.Tile).border(1.dp, CtrlColors.Outline, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.AutoMirrored.Outlined.InsertDriveFile, null, Modifier.size(28.dp), tint = CtrlColors.Text)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text(a.filename, style = MaterialTheme.typography.bodyMedium, maxLines = textLines(1), overflow = TextOverflow.MiddleEllipsis)
            Text(fileSize(a.size), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
        }
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Outlined.Download, stringResource(R.string.save), Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onSave).padding(6.dp), tint = CtrlColors.Text)
    }
}

/** Voice messages and audio files: play right here. */
@Composable
private fun AudioPlayer(s: Session, a: Attachment) {
    val ctx = LocalContext.current
    val voice = a.waveform != null
    var player by remember(a.url) { mutableStateOf<MediaPlayer?>(null) }
    var playing by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var preparing by remember { mutableStateOf(false) }
    DisposableEffect(a.url) { onDispose { player?.release() } }
    LaunchedEffect(playing) {
        while (playing) {
            player?.let { p -> if (p.duration > 0) progress = p.currentPosition.toFloat() / p.duration }
            kotlinx.coroutines.delay(250)
        }
    }
    Column(
        Modifier.widthIn(max = 320.dp).clip(RoundedCornerShape(12.dp)).background(PulseColors.Tile).border(1.dp, CtrlColors.Outline, RoundedCornerShape(12.dp)).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(if (voice) Icons.Outlined.Mic else Icons.Outlined.AudioFile, null, Modifier.size(20.dp), tint = CtrlColors.Text)
            Spacer(Modifier.width(8.dp))
            Text(if (voice) stringResource(R.string.voice_message) else a.filename, style = MaterialTheme.typography.bodyMedium, maxLines = textLines(1), overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.weight(1f, fill = false))
            a.durationSecs?.let { d ->
                Spacer(Modifier.width(8.dp))
                Text("%d:%02d".format(d.toLong() / 60, d.toLong() % 60), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow, stringResource(R.string.play),
                Modifier.size(36.dp).clip(CircleShape).background(CtrlColors.Accent).clickable(enabled = !preparing) {
                    val p = player
                    if (p == null) {
                        preparing = true
                        s.scope.launch {
                            runCatching { ctx.container.images.download(a.url, a.filename) }.onSuccess { f ->
                                val mp = MediaPlayer()
                                runCatching {
                                    mp.setDataSource(f.path)
                                    mp.setOnCompletionListener { playing = false; progress = 1f }
                                    mp.prepare()
                                    mp.start()
                                    player = mp
                                    playing = true
                                }.onFailure { mp.release(); ctx.toast(ctx.humanize(it)) }
                            }.onFailure { ctx.toast(ctx.humanize(it)) }
                            preparing = false
                        }
                    } else if (playing) {
                        p.pause(); playing = false
                    } else {
                        p.start(); playing = true
                    }
                }.padding(6.dp),
                tint = CtrlColors.OnAccent,
            )
            Spacer(Modifier.width(10.dp))
            com.vknxworks.fluxctrl.ui.components.CtrlProgressBar(progress, Modifier.weight(1f))
        }
    }
}

@Composable
private fun EmbedView(s: Session, m: Message, e: Embed, idx: Int, guild: Long?) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val h24 = ctx.container.settings.settings.collectAsState().value.clock24h
    val kind = e.kind ?: "rich"
    val openEmbed = { nav.navigate(ViewerRoute(m.channelId, m.id, embed = idx)) }
    // Plain image and GIF links show as the picture alone.
    if (kind == "image" || kind == "gifv") {
        val media = if (kind == "gifv") e.thumbnail else e.thumbnail ?: e.image
        // Only through the service's own media proxy, never from the address the sender chose (it would learn your IP and that you read it).
        if (media?.proxyUrl != null) {
            Picture(previewUrl(media.proxyUrl, 600, 600), media.width, media.height, 250, 300, false, if (kind == "gifv") "GIF" else null, onOpen = openEmbed)
            return
        }
    }
    Row(
        Modifier.widthIn(max = 420.dp).height(IntrinsicSize.Min).clip(RoundedCornerShape(10.dp)).background(PulseColors.Tile),
    ) {
        Box(Modifier.width(4.dp).fillMaxHeight().background(e.color?.takeIf { it != 0L }?.let { roleColor(it) } ?: CtrlColors.Outline))
        Column(Modifier.weight(1f).padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            e.provider?.name?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted) }
            e.author?.let { a ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    a.proxyIconUrl?.let { RemoteImage(it, Modifier.size(20.dp).clip(CircleShape), maxPx = 64); Spacer(Modifier.width(6.dp)) }
                    Text(a.name, style = MaterialTheme.typography.labelLarge)
                }
            }
            e.title?.let { t ->
                val u = e.url
                Text(
                    t, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold), color = if (u != null) CtrlColors.AccentText else CtrlColors.Text,
                    modifier = if (u != null) Modifier.clickable { linkTarget(u)?.let { nav.open(it) } ?: openUrl(ctx, u) } else Modifier,
                )
            }
            e.description?.let { RichText(it, s, guild, style = MaterialTheme.typography.bodyMedium) }
            if (e.fields.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    for (f in e.fields) {
                        Column(if (f.inline) Modifier.widthIn(min = 100.dp, max = 180.dp) else Modifier.fillMaxWidth()) {
                            Text(f.name, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                            RichText(f.value, s, guild, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            val img = e.image
            val th = e.thumbnail
            if (img?.proxyUrl != null) Picture(previewUrl(img.proxyUrl, 600, 600), img.width, img.height, 220, 240, false, onOpen = openEmbed)
            else if (th?.proxyUrl != null && (kind == "video" || kind == "article")) Picture(previewUrl(th.proxyUrl, 440, 320), th.width, th.height, 220, 160, false, onOpen = openEmbed)
            if (e.footer != null || e.timestamp != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    e.footer?.let { f -> f.proxyIconUrl?.let { RemoteImage(it, Modifier.size(16.dp).clip(CircleShape), maxPx = 48); Spacer(Modifier.width(6.dp)) } }
                    var text = e.footer?.text.orEmpty()
                    parseTimeMs(e.timestamp)?.let { ts -> if (text.isNotEmpty()) text += " • "; text += Times.message(ctx, ts, h24) }
                    Text(text, style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
                }
            }
        }
        val th = e.thumbnail
        if (e.image == null && th?.proxyUrl != null && kind != "video" && kind != "article") {
            Box(Modifier.padding(10.dp)) { Picture(previewUrl(th.proxyUrl, 160, 160), th.width, th.height, 80, 80, false, onOpen = openEmbed) }
        }
    }
}

@Composable
private fun PollView(s: Session, m: Message) {
    val pl = m.poll ?: return
    val ctx = LocalContext.current
    val counts = pl.results
    val total = counts?.answerCounts?.sumOf { it.count } ?: 0
    val voted = counts?.answerCounts?.any { it.meVoted } == true
    val ended = counts?.isFinalized == true || (parseTimeMs(pl.expiry)?.let { it < System.currentTimeMillis() } == true)
    Column(
        Modifier.widthIn(max = 420.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(PulseColors.Tile).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(pl.question.text.orEmpty(), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
        for (a in pl.answers) {
            val n = counts?.answerCounts?.firstOrNull { it.id == a.answerId }?.count ?: 0
            val mine = counts?.answerCounts?.any { it.id == a.answerId && it.meVoted } == true
            val emoji = a.pollMedia.emoji?.takeIf { it.id == null }?.name.orEmpty()
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).border(1.dp, if (mine) CtrlColors.Accent else CtrlColors.Outline, RoundedCornerShape(10.dp))
                    .clickable(enabled = !ended) {
                        val answers = if (mine) emptyList() else listOf(a.answerId)
                        s.scope.launch { runCatching { s.rest.vote(m.channelId, m.id, answers) }.onFailure { ctx.toast(ctx.humanize(it)) } }
                    }.padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("$emoji ${a.pollMedia.text.orEmpty()}".trim(), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (voted || ended) Text("${if (total > 0) n * 100 / total else 0}%", style = MaterialTheme.typography.labelMedium, color = CtrlColors.Muted)
                    if (mine) Icon(Icons.Outlined.Check, null, Modifier.size(16.dp), tint = CtrlColors.AccentText)
                }
                if (voted || ended) com.vknxworks.fluxctrl.ui.components.CtrlProgressBar(if (total > 0) n.toFloat() / total else 0f, color = CtrlColors.Accent)
            }
        }
        Text(
            if (ended) ctx.pl(total.toLong(), R.string.n_votes_closed_one, R.string.n_votes_closed_other) else ctx.pl(total.toLong(), R.string.n_votes_one, R.string.n_votes_other),
            style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted,
        )
    }
}

/** A reaction's emoji: the custom picture or the character. */
@Composable
fun EmojiGlyph(s: Session, e: Emoji, size: Dp) {
    val id = e.id
    if (id != null) RemoteImage(emojiUrl(s.ep, id, 64), Modifier.size(size), contentScale = ContentScale.Fit, maxPx = 64, placeholder = Color.Transparent)
    else Text(e.name.orEmpty(), fontSize = (size.value * 0.85f).sp, lineHeight = (size.value).sp)
}

/** Adds or removes your reaction. */
fun toggleReaction(s: Session, ctx: android.content.Context, channel: Long, message: Long, e: Emoji, add: Boolean) {
    s.scope.launch { runCatching { s.rest.react(channel, message, e, add) }.onFailure { ctx.toast(ctx.humanize(it)) } }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Reactions(s: Session, m: Message) {
    if (m.reactions.isEmpty()) return
    val ctx = LocalContext.current
    val hooks = LocalChatHooks.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        for (r in m.reactions) {
            Row(
                Modifier.heightIn(min = 32.dp).clip(RoundedCornerShape(10.dp)).background(if (r.me) CtrlColors.Accent.copy(alpha = 0.25f) else PulseColors.Tile)
                    .border(1.dp, if (r.me) CtrlColors.Accent else CtrlColors.Outline, RoundedCornerShape(10.dp))
                    .combinedClickable(onClick = { toggleReaction(s, ctx, m.channelId, m.id, r.emoji, !r.me) }, onLongClick = { hooks?.whoReacted?.invoke(m, r.emoji) })
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EmojiGlyph(s, r.emoji, 18.dp)
                Spacer(Modifier.width(4.dp))
                Text(r.count.toString(), style = MaterialTheme.typography.labelMedium)
            }
        }
        Box(
            Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(PulseColors.Tile).border(1.dp, CtrlColors.Outline, RoundedCornerShape(10.dp))
                .clickable { hooks?.pickReaction?.invoke(m) },
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Outlined.AddReaction, stringResource(R.string.add_reaction), Modifier.size(18.dp), tint = CtrlColors.Muted) }
    }
}

