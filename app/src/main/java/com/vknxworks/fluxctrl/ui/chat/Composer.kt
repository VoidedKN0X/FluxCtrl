package com.vknxworks.fluxctrl.ui.chat

import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.ChannelType
import com.vknxworks.fluxctrl.data.flux.Emoji
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.Perms
import com.vknxworks.fluxctrl.data.flux.ReplyTo
import com.vknxworks.fluxctrl.data.flux.Snowflake
import com.vknxworks.fluxctrl.data.flux.Unsent
import com.vknxworks.fluxctrl.data.flux.Upload
import com.vknxworks.fluxctrl.data.flux.edit
import com.vknxworks.fluxctrl.data.flux.send
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.channelIcon
import com.vknxworks.fluxctrl.ui.fileSize
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.lock.AppLock
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What's being written in one channel (kept while its chat is open). */
class ComposerState(val channel: Long) {
    var text by mutableStateOf(TextFieldValue(""))
    var reply by mutableStateOf<Message?>(null)
    var mention by mutableStateOf(true)
    var editing by mutableStateOf<Long?>(null)
    val files = mutableStateListOf<Upload>()

    /** What suggestions put in the text ("@Alex") and what it becomes when sent ("<@123>"). */
    val tokens = mutableListOf<Pair<String, String>>()
    var cooldownUntil = 0L
    var picker by mutableStateOf(false)

    fun replyTo(m: Message) {
        reply = m
        editing = null
        mention = true
    }

    fun edit(m: Message) {
        editing = m.id
        reply = null
        text = TextFieldValue(m.content, TextRange(m.content.length))
    }

    fun insert(t: String) {
        val v = text
        val start = v.selection.start.coerceIn(0, v.text.length)
        val end = v.selection.end.coerceIn(0, v.text.length)
        val nt = v.text.substring(0, start) + t + v.text.substring(end)
        text = TextFieldValue(nt, TextRange(start + t.length))
    }

    private class Failed(val id: Long, val typed: TextFieldValue, val shown: List<Pair<String, String>>)

    /** Changes that couldn't be saved while something else was being written: they come back once that is sent or left. */
    private val later = ArrayDeque<Failed>()

    /** A changed message that couldn't be saved: back into the field. False: later, something else is being written by now. */
    fun takeBack(id: Long, typed: TextFieldValue, shown: List<Pair<String, String>>): Boolean {
        later.removeAll { it.id == id }
        later += Failed(id, typed, shown)
        return nextChange()
    }

    /** The field is free: the next change that couldn't be saved. */
    fun nextChange(): Boolean {
        if (text.text.isNotEmpty() || files.isNotEmpty() || reply != null || editing != null) return false
        val c = later.removeFirstOrNull() ?: return false
        editing = c.id
        text = c.typed
        tokens += c.shown
        return true
    }

    fun cancel() {
        if (editing != null) text = TextFieldValue("")
        reply = null
        editing = null
        nextChange()
    }
}

/** Channels where only threads can be posted can't have a composer. */
fun hasComposer(kind: Int) = kind != ChannelType.FORUM && kind != ChannelType.MEDIA && kind != ChannelType.CATEGORY

private sealed interface Suggestion {
    val title: String
    val subtitle: String?
}

private data class SugUser(val id: Long, override val title: String, override val subtitle: String?) : Suggestion
private data class SugIcon(val kind: String, override val title: String, override val subtitle: String?, val replace: String, val token: Pair<String, String>?) : Suggestion
private data class SugEmoji(val emoji: Emoji, override val title: String, val ch: String?) : Suggestion {
    override val subtitle: String? = null
}


/**
 * Writing a message: the text field (Enter makes a new line unless "Enter sends" is on), files to attach (as spoilers
 * if you like), emoji and stickers, replies (pinging the author or not), editing your messages, and suggestions
 * while you type: @people, roles, @everyone/@here, #channels, :emoji:. Typing is announced as you type.
 */
@Composable
fun Composer(s: Session, state: ComposerState, onSent: () -> Unit) {
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val c = ctx.container
    val prefs by c.settings.settings.collectAsState()
    val st = s.store
    val channel = state.channel
    val ch = st.channels[channel]
    val guild = ch?.guildId
    val canSend = st.canSend(channel)
    val attachOk = ch?.isPrivate() == true || st.can(channel, Perms.ATTACH_FILES)
    val archived = ch?.threadMetadata?.archived == true

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris: List<Uri> ->
        s.scope.launch {
            for (u in uris) {
                val got = withContext(Dispatchers.IO) {
                    runCatching {
                        val (name, size) = ctx.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cur ->
                            if (cur.moveToFirst()) (cur.getString(0) ?: "file") to (if (cur.isNull(1)) -1L else cur.getLong(1)) else null
                        } ?: ("file" to -1L)
                        // Bigger than the server takes: said now, not after the upload (as on Linux).
                        if (size > s.ep.maxAttachmentSize) error(texts.getString(R.string.file_too_big_for_server, name, fileSize(s.ep.maxAttachmentSize)))
                        val bytes = ctx.contentResolver.openInputStream(u)?.use { it.readBytes() } ?: error("no data")
                        if (bytes.size > s.ep.maxAttachmentSize) error(texts.getString(R.string.file_too_big_for_server, name, fileSize(s.ep.maxAttachmentSize)))
                        Upload(name, bytes, ctx.contentResolver.getType(u) ?: "application/octet-stream")
                    }
                }
                got.onSuccess { state.files += it }.onFailure { ctx.toast(ctx.humanize(it)) }
            }
        }
    }

    fun outgoing(): String {
        var t = state.text.text
        for ((shown, raw) in state.tokens.asReversed()) t = t.replace(shown, raw)
        return c.emoji.replaceShortcodes(t)
    }

    fun send() {
        val text = outgoing()
        val files = state.files.toList()
        if (text.isBlank() && files.isEmpty()) return
        if (text.length > s.ep.maxMessageLength) {
            ctx.toast(texts.getString(R.string.message_too_long, s.ep.maxMessageLength))
            return
        }
        // Slow mode (moderators are exempt).
        val slow = st.channels[channel]?.rateLimitPerUser ?: 0
        val exempt = st.can(channel, Perms.MANAGE_MESSAGES)
        val now = Snowflake.nowMs()
        if (slow > 0 && !exempt && now < state.cooldownUntil) {
            ctx.toast(texts.getString(R.string.slow_mode_wait, ((state.cooldownUntil - now) / 1000 + 1).toInt()))
            return
        }
        val reply = state.reply?.let { ReplyTo(it.id, it.channelId, guild, state.mention && it.author.id != s.me()) }
        val editing = state.editing
        val typed = state.text
        val tokens = state.tokens.toList()
        state.text = TextFieldValue("")
        state.files.clear()
        state.tokens.clear()
        state.reply = null
        state.editing = null
        if (slow > 0) state.cooldownUntil = now + slow * 1000L
        s.typingDone(channel)
        if (editing != null) {
            s.scope.launch {
                runCatching { s.rest.edit(channel, editing, text) }.onFailure {
                    if (it is CancellationException) throw it   // signed out, or another account, while it was on its way
                    val back = state.takeBack(editing, typed, tokens)
                    ctx.toast(if (back) ctx.humanize(it) else texts.getString(R.string.change_comes_back))
                }.onSuccess { state.nextChange() }
            }
            return
        }
        s.post(channel, Unsent(text, reply, files))
        onSent()
        state.nextChange()
    }

    fun sendSticker(id: Long) {
        val reply = state.reply?.let { ReplyTo(it.id, it.channelId, guild, state.mention) }
        state.cancel()
        s.scope.launch { runCatching { s.rest.send(channel, "", reply, emptyList(), listOf(id), false, Snowflake.nonce()) }.onFailure { ctx.toast(ctx.humanize(it)) } }
    }

    fun insertEmoji(e: Emoji) {
        if (e.id != null) {
            val shown = ":${e.name.orEmpty()}:"
            state.tokens += shown to e.messageForm()
            state.insert(shown)
        } else state.insert(e.name.orEmpty())
    }

    // ---------- suggestions ----------
    val cursor = state.text.selection.start.coerceIn(0, state.text.text.length)
    val before = state.text.text.substring(0, cursor)
    val tokStart = before.indexOfLast { it.isWhitespace() } + 1
    val tok = before.substring(tokStart)
    val suggestions: List<Suggestion> = remember(tok, s.rev.intValue) {
        if (tok.isEmpty()) return@remember emptyList()
        val q = tok.substring(1)
        val ql = q.lowercase()
        when (tok[0]) {
            '@' -> buildList {
                val ids = st.findMembers(guild, channel, q, 8)
                if (guild != null && ids.size < 3 && q.isNotEmpty()) s.searchMembers(guild, q)
                for (u in ids) {
                    val user = st.user(u) ?: continue
                    add(SugUser(u, st.displayName(guild, u), user.username))
                }
                if (guild != null) {
                    val canAll = st.can(channel, Perms.MENTION_EVERYONE)
                    st.guilds[guild]?.roles?.filter { it.id != guild && (it.mentionable || canAll) && it.name.lowercase().startsWith(ql) }?.take(4)?.forEach { r ->
                        add(SugIcon("role", r.name, texts.getString(R.string.role), "@${r.name} ", "@${r.name}" to "<@&${r.id}>"))
                    }
                    if (canAll) for (w in listOf("everyone", "here")) if (w.startsWith(ql)) {
                        add(SugIcon("at", "@$w", texts.getString(if (w == "everyone") R.string.notify_everyone else R.string.notify_here), "@$w ", null))
                    }
                }
            }
            '#' -> if (guild == null) emptyList() else st.sections(guild).flatMap { it.channels }.filter { !it.isVoice() && it.name.orEmpty().lowercase().startsWith(ql) }.take(6)
                .map { SugIcon("ch${it.kind}", it.name.orEmpty(), null, "#${it.name} ", "#${it.name}" to "<#${it.id}>") }
            ':' -> if (q.length < 2 || q.contains(':')) emptyList() else buildList {
                st.usableEmoji(guild).map { it.second }.filter { it.name.orEmpty().lowercase().contains(ql) }.take(4).forEach { add(SugEmoji(it, ":${it.name}:", null)) }
                c.emoji.search(q, 6).forEach { add(SugEmoji(Emoji(name = it.ch), ":${it.names[0]}:", it.ch)) }
            }
            else -> emptyList()
        }
    }

    fun replaceToken(with: String) {
        val t = state.text.text
        val nt = t.substring(0, tokStart) + with + t.substring(cursor)
        state.text = TextFieldValue(nt, TextRange(tokStart + with.length))
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (suggestions.isNotEmpty() && canSend) {
            LazyColumn(Modifier.weight(1f, fill = false).fillMaxWidth().heightIn(max = 240.dp).clip(RoundedCornerShape(18.dp)).background(PulseColors.Card).border(1.dp, CtrlColors.Outline, RoundedCornerShape(18.dp))) {
                items(suggestions) { sg ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            when (sg) {
                                is SugUser -> {
                                    val shown = "@${sg.title}"
                                    state.tokens += shown to "<@${sg.id}>"
                                    replaceToken("$shown ")
                                }
                                is SugIcon -> {
                                    sg.token?.let { state.tokens += it }
                                    replaceToken(sg.replace)
                                }
                                is SugEmoji -> if (sg.ch != null) replaceToken("${sg.ch} ") else {
                                    state.tokens += sg.title to sg.emoji.messageForm()
                                    replaceToken("${sg.title} ")
                                }
                            }
                        }.padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        when (sg) {
                            is SugUser -> st.user(sg.id)?.let { UserAvatar(it, 28.dp) }
                            is SugEmoji -> Box(Modifier.size(28.dp), contentAlignment = Alignment.Center) { EmojiGlyph(s, sg.emoji, 24.dp) }
                            is SugIcon -> Icon(
                                when {
                                    sg.kind == "role" -> Icons.Outlined.Groups
                                    sg.kind == "at" -> Icons.Outlined.AlternateEmail
                                    else -> channelIcon(com.vknxworks.fluxctrl.data.flux.Channel(kind = sg.kind.removePrefix("ch").toIntOrNull() ?: 0))
                                },
                                null, Modifier.size(24.dp), tint = CtrlColors.Muted,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sg.title, style = MaterialTheme.typography.bodyMedium, maxLines = textLines(1), overflow = TextOverflow.Ellipsis)
                            sg.subtitle?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis) }
                        }
                    }
                }
            }
        }
        val reply = state.reply
        if (reply != null || state.editing != null || state.files.isNotEmpty()) {
            // The field gets its room first, and these take what is left and scroll: with large text on a phone on its side they pushed it behind the keyboard.
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (reply != null || state.editing != null) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        val mine = reply?.author?.id == s.me()
                        Text(
                            if (reply != null) stringResource(R.string.replying_to, st.displayName(guild, reply.author.id)) else stringResource(R.string.editing_message),
                            style = MaterialTheme.typography.labelLarge, color = CtrlColors.Muted, maxLines = textLines(1), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                        )
                        if (reply != null && !mine) {
                            Text(
                                "@", style = MaterialTheme.typography.labelLarge, color = if (state.mention) CtrlColors.OnAccent else CtrlColors.Muted,
                                modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(if (state.mention) CtrlColors.Accent else PulseColors.Tile).clickable { state.mention = !state.mention }.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                        }
                        Icon(Icons.Outlined.Close, stringResource(R.string.cancel), Modifier.size(32.dp).clip(CircleShape).clickable { state.cancel() }.padding(6.dp), tint = CtrlColors.Muted)
                    }
                }
                if (state.files.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.files.forEachIndexed { i, f ->
                            Row(Modifier.clip(RoundedCornerShape(12.dp)).background(PulseColors.Tile).padding(start = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("${f.filename} · ${fileSize(f.data.size.toLong())}", style = MaterialTheme.typography.labelMedium, maxLines = textLines(1), overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.widthIn(max = 180.dp))
                                Icon(
                                    if (f.spoiler) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility, stringResource(R.string.mark_spoiler),
                                    Modifier.size(36.dp).clip(CircleShape).clickable { state.files[i] = f.copy(spoiler = !f.spoiler) }.padding(8.dp),
                                    tint = if (f.spoiler) CtrlColors.AccentText else CtrlColors.Muted,
                                )
                                Icon(Icons.Outlined.Close, stringResource(R.string.remove), Modifier.size(36.dp).clip(CircleShape).clickable { state.files.removeAt(i) }.padding(8.dp), tint = CtrlColors.Muted)
                            }
                        }
                    }
                }
            }
        }
        Row(verticalAlignment = Alignment.Bottom) {
            Icon(
                Icons.Outlined.Add, stringResource(R.string.attach_files),
                Modifier.size(44.dp).clip(CircleShape).background(PulseColors.Tile).clickable(enabled = canSend && attachOk) { AppLock.expectReturn(); pick.launch(arrayOf("*/*")) }
                    .padding(10.dp).alpha(if (canSend && attachOk) 1f else 0.4f),
                tint = CtrlColors.Text,
            )
            Spacer(Modifier.width(6.dp))
            Row(
                Modifier.weight(1f).heightIn(min = 44.dp).clip(RoundedCornerShape(22.dp)).background(PulseColors.Card).border(1.dp, CtrlColors.Outline, RoundedCornerShape(22.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val placeholder = when {
                    archived -> stringResource(R.string.thread_archived)
                    !canSend -> stringResource(R.string.cant_send)
                    ch?.isPrivate() == true -> stringResource(R.string.message_to, "@" + st.channelName(channel))
                    else -> stringResource(R.string.message_to, "#" + st.channelName(channel))
                }
                Box(Modifier.weight(1f).padding(start = 16.dp, top = 10.dp, bottom = 10.dp)) {
                    if (state.text.text.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = CtrlColors.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BasicTextField(
                        value = state.text,
                        onValueChange = {
                            val changed = it.text != state.text.text
                            state.text = it
                            if (changed && it.text.isNotEmpty() && state.editing == null) s.typing(channel)
                        },
                        enabled = canSend,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = CtrlColors.Text),
                        cursorBrush = SolidColor(CtrlColors.Accent),
                        maxLines = textLines(6),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = if (prefs.enterSends) ImeAction.Send else ImeAction.Default),
                        keyboardActions = KeyboardActions(onSend = { send() }),
                        // Screen readers say what the field is for.
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder }.onPreviewKeyEvent { e ->
                            if (e.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                            when {
                                (e.key == Key.Enter || e.key == Key.NumPadEnter) && !e.isShiftPressed && prefs.enterSends -> { send(); true }
                                e.key == Key.Escape && (state.reply != null || state.editing != null) -> { state.cancel(); true }
                                // Up in an empty field edits your last message.
                                e.key == Key.DirectionUp && state.text.text.isEmpty() -> {
                                    val last = st.messages[channel]?.list?.lastOrNull { it.author.id == s.me() && it.id != 0L }
                                    if (last != null) { state.edit(last); true } else false
                                }
                                else -> false
                            }
                        },
                    )
                }
                Icon(Icons.Outlined.EmojiEmotions, stringResource(R.string.emoji), Modifier.size(44.dp).clip(CircleShape).clickable(enabled = canSend) { state.picker = true }.padding(10.dp), tint = CtrlColors.Muted)
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.AutoMirrored.Outlined.Send, stringResource(R.string.send),
                Modifier.size(44.dp).clip(CircleShape).background(CtrlColors.Accent).clickable(enabled = canSend) { send() }.padding(11.dp).alpha(if (canSend) 1f else 0.4f),
                tint = CtrlColors.OnAccent,
            )
        }
    }
    if (state.picker) EmojiPickerSheet(s, channel, withStickers = true, onDismiss = { state.picker = false }) { p ->
        state.picker = false
        when (p) {
            is Picked.E -> insertEmoji(p.emoji)
            is Picked.Sticker -> sendSticker(p.id)
        }
    }
}
