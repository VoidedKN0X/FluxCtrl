package com.vknxworks.fluxctrl.ui.chat

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import kotlinx.coroutines.launch

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.Block
import com.vknxworks.fluxctrl.data.flux.Inline
import com.vknxworks.fluxctrl.data.flux.Markdown
import com.vknxworks.fluxctrl.data.flux.emojiUrl
import com.vknxworks.fluxctrl.ui.RemoteImage
import com.vknxworks.fluxctrl.ui.Times
import com.vknxworks.fluxctrl.ui.linkTarget
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.openUrl
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.PulseColors

/**
 * Fluxer's markdown drawn: bold, italics, underline, strikethrough, spoilers (tap to reveal), inline code and code
 * blocks, quotes, headings, subtext, lists, links, mentions (tap a person for their profile, a channel to open it),
 * custom emoji (big when a message is only emoji), timestamps and slash command mentions.
 */
@Composable
fun RichText(text: String, s: Session, guild: Long?, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge, color: Color = CtrlColors.Text, maxLines: Int = Int.MAX_VALUE) {
    val blocks = remember(text) { Markdown.parse(text) }
    val big = remember(blocks) { Markdown.emojiOnly(blocks) != null }
    Column(modifier) {
        Blocks(blocks, s, guild, if (big) style.copy(fontSize = 38.sp, lineHeight = 46.sp) else style, color, maxLines, big)
    }
}

@Composable
private fun Blocks(blocks: List<Block>, s: Session, guild: Long?, style: TextStyle, color: Color, maxLines: Int, big: Boolean) {
    for (b in blocks) {
        when (b) {
            is Block.Text -> InlineText(b.c, s, guild, style, color, maxLines, big)
            is Block.Heading -> InlineText(
                b.c, s, guild,
                style.copy(fontWeight = FontWeight.Bold, fontSize = when (b.level) { 1 -> 24.sp; 2 -> 20.sp; else -> 17.sp }, lineHeight = when (b.level) { 1 -> 30.sp; 2 -> 26.sp; else -> 22.sp }),
                color, maxLines, false,
            )
            is Block.Subtext -> InlineText(b.c, s, guild, style.copy(fontSize = 12.sp, lineHeight = 16.sp), CtrlColors.Muted, maxLines, false)
            is Block.Item -> Row(Modifier.padding(start = (b.depth * 16).dp)) {
                Text(if (b.number != null) "${b.number}." else "•", style = style, color = color, modifier = Modifier.width(22.dp))
                InlineText(b.content, s, guild, style, color, maxLines, false)
            }
            is Block.Quote -> Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 2.dp)) {
                Box(Modifier.width(3.dp).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(CtrlColors.Muted.copy(alpha = 0.6f)))
                Spacer(Modifier.width(10.dp))
                Column { Blocks(b.blocks, s, guild, style, color, maxLines, false) }
            }
            is Block.Code -> Box(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).clip(RoundedCornerShape(10.dp)).background(PulseColors.Tile)
                    .horizontalScroll(rememberScrollState()).padding(10.dp),
            ) {
                Text(b.code, style = style.copy(fontFamily = FontFamily.Monospace, fontSize = 13.sp, lineHeight = 18.sp), color = color, softWrap = false)
            }
        }
    }
}

@Composable
private fun InlineText(inl: List<Inline>, s: Session, guild: Long?, style: TextStyle, color: Color, maxLines: Int, big: Boolean) {
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val prefs = ctx.container.settings.settings.collectAsState().value
    val revealed = remember(inl) { mutableStateListOf<Int>() }
    val accent = CtrlColors.AccentText
    val mentionBg = CtrlColors.Accent.copy(alpha = 0.22f)
    val tile = PulseColors.Tile
    val muted = CtrlColors.Muted
    val emojis = HashMap<String, Long>()
    var spoilerN = 0
    val st = s.store
    fun click(tag: String, f: () -> Unit) = LinkAnnotation.Clickable(tag, TextLinkStyles(), { f() })
    val annotated: AnnotatedString = buildAnnotatedString {
        fun add(list: List<Inline>, hidden: Boolean) {
            for (x in list) when (x) {
                is Inline.Text -> append(x.text)
                Inline.Break -> append("\n")
                is Inline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { add(x.c, hidden) }
                is Inline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { add(x.c, hidden) }
                is Inline.Underline -> withStyle(SpanStyle(textDecoration = TextDecoration.Underline)) { add(x.c, hidden) }
                is Inline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) { add(x.c, hidden) }
                is Inline.Spoiler -> {
                    val n = spoilerN++
                    val show = prefs.revealSpoilers || n in revealed
                    if (show) {
                        withStyle(SpanStyle(background = tile)) { add(x.c, hidden) }
                    } else {
                        withLink(click("spoiler$n") { revealed.add(n) }) {
                            withStyle(SpanStyle(background = muted, color = muted)) { add(x.c, true) }
                        }
                    }
                }
                is Inline.Code -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = tile, fontSize = (style.fontSize.takeIf { it != TextUnit.Unspecified }?.value?.times(0.9f) ?: 14f).sp)) { append(x.text) }
                is Inline.Link -> {
                    if (hidden) add(x.text, true) else withLink(click("link") { linkTarget(x.url)?.let { nav.open(it) } ?: openUrl(ctx, x.url) }) {
                        withStyle(SpanStyle(color = accent, textDecoration = if (x.masked) TextDecoration.Underline else null)) { add(x.text, false) }
                    }
                }
                is Inline.User -> {
                    if (guild != null) s.wantMember(guild, x.id)
                    withLink(click("u${x.id}") { nav.navigate(ProfileRoute(x.id, guild ?: 0)) }) {
                        withStyle(SpanStyle(color = accent, background = mentionBg, fontWeight = FontWeight.SemiBold)) { append("@${st.displayName(guild, x.id)}") }
                    }
                }
                is Inline.Role -> {
                    val r = st.role(guild, x.id)
                    val c = r?.colour()?.takeIf { it != 0L }?.let { com.vknxworks.fluxctrl.ui.roleColor(it) } ?: accent
                    withStyle(SpanStyle(color = c, background = c.copy(alpha = 0.18f), fontWeight = FontWeight.SemiBold)) { append("@${r?.name ?: texts.getString(com.vknxworks.fluxctrl.R.string.unknown_role)}") }
                }
                is Inline.Channel -> withLink(click("c${x.id}") { nav.navigate(ChatRoute(x.id)) }) {
                    withStyle(SpanStyle(color = accent, background = mentionBg, fontWeight = FontWeight.SemiBold)) { append("#${st.channelName(x.id)}") }
                }
                Inline.Everyone -> withStyle(SpanStyle(color = accent, background = mentionBg, fontWeight = FontWeight.SemiBold)) { append("@everyone") }
                Inline.Here -> withStyle(SpanStyle(color = accent, background = mentionBg, fontWeight = FontWeight.SemiBold)) { append("@here") }
                is Inline.Emoji -> {
                    val key = "e${x.id}"
                    emojis[key] = x.id
                    appendInlineContent(key, ":${x.name}:")
                }
                is Inline.Timestamp -> withStyle(SpanStyle(background = tile)) { append(Times.stamp(ctx, x.secs, x.style, prefs.clock24h)) }
                is Inline.Command -> withStyle(SpanStyle(color = accent, background = mentionBg, fontWeight = FontWeight.SemiBold)) { append("/${x.name}") }
                is Inline.GuildNav -> withStyle(SpanStyle(color = accent, background = mentionBg)) { append(x.name) }
            }
        }
        add(inl, false)
    }
    val size = if (big) 2.4.em else 1.35.em
    val inline = emojis.mapValues { (_, id) ->
        InlineTextContent(Placeholder(size, size, PlaceholderVerticalAlign.TextCenter)) {
            RemoteImage(emojiUrl(s.ep, id, if (big) 96 else 48), Modifier.fillMaxWidth().fillMaxHeight(), contentScale = androidx.compose.ui.layout.ContentScale.Fit, maxPx = 96, placeholder = Color.Transparent)
        }
    }
    Text(annotated, style = style, color = color, maxLines = maxLines, inlineContent = inline, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}
