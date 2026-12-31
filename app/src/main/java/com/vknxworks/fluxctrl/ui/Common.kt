package com.vknxworks.fluxctrl.ui

import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import kotlinx.coroutines.launch

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.ConnectivityManager
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Podcasts
import androidx.compose.material.icons.outlined.Tag
import androidx.compose.material.icons.outlined.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.ApiError
import com.vknxworks.fluxctrl.data.flux.Channel
import com.vknxworks.fluxctrl.data.flux.ChannelType
import com.vknxworks.fluxctrl.data.flux.User
import com.vknxworks.fluxctrl.data.flux.avatarUrl
import com.vknxworks.fluxctrl.data.flux.guildIconUrl
import com.vknxworks.fluxctrl.data.settings.LoadMedia
import com.vknxworks.fluxctrl.ui.lock.AppLock
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

// ---------- The session ----------

/** The signed-in session (null while signed out). */
@Composable
fun session(): Session? {
    val c = LocalContext.current.container
    val s by c.session.collectAsState()
    return s
}

/** Reading this makes the caller redraw whenever the session's data changed. */
@Composable
fun Session.tick(): Int = rev.intValue

// ---------- Words and numbers ----------

/** The singular or plural string for [n] (French uses the singular for 0, as on Linux). */
fun Context.pl(n: Long, one: Int, other: Int): String {
    val single = n == 1L || (n == 0L && Locale.getDefault().language == "fr")
    return getString(if (single) one else other, n.toInt())
}

/** The failure [e] in plain words, as FluxCtrl for Linux says it (no addresses: they're long). */
fun Context.humanize(e: Throwable): String = when (e) {
    is ApiError.Unauthorized -> getString(R.string.signed_out_by_server)
    is ApiError.CaptchaNeeded -> getString(R.string.err_captcha)
    is ApiError.RateLimited -> getString(R.string.err_slow_down)
    is ApiError.NoAnswer -> getString(R.string.err_no_answer)
    is ApiError.HttpsOnly -> getString(R.string.err_https_only)
    is ApiError.Network -> getString(R.string.err_network)
    is ApiError.Decode -> getString(R.string.err_unexpected)
    is ApiError.Http -> when {
        e.status == 429 -> getString(R.string.err_slow_down)
        e.code == "FEATURE_TEMPORARILY_DISABLED" -> getString(R.string.err_feature_off)
        e.text.isNotEmpty() -> e.fieldMessage()?.takeIf { it != e.text }?.let { "${e.text} $it" } ?: e.text
        e.status == 403 -> getString(R.string.err_no_permission)
        e.status == 404 -> getString(R.string.err_not_found)
        e.status == 413 -> getString(R.string.err_too_big)
        else -> getString(R.string.err_server_answered, e.status)
    }
    // Android's own words are English and for developers.
    else -> getString(R.string.err_something)
}

fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()
fun Context.toast(id: Int) = Toast.makeText(this, id, Toast.LENGTH_SHORT).show()

/** "online", "idle", "dnd", "invisible", "offline" in words. */
fun Context.statusName(s: String): String = getString(
    when (s) {
        "online" -> R.string.status_online
        "idle" -> R.string.status_idle
        "dnd" -> R.string.status_dnd
        "invisible" -> R.string.status_invisible
        else -> R.string.status_offline
    },
)

fun statusColor(s: String): Color = when (s) {
    "online" -> Color(0xFF23A55A)
    "idle" -> Color(0xFFF0B232)
    "dnd" -> Color(0xFFF23F43)
    else -> Color(0xFF80848E)
}

/** A role or embed colour (0xRRGGBB). */
fun roleColor(c: Long): Color = Color(0xFF000000 or (c and 0xFFFFFF))

/** A file size: "820 KB", "3.1 MB". */
fun fileSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${bytes / 1024} KB"
    else -> String.format(Locale.getDefault(), "%.1f MB", bytes / 1_048_576.0)
}

// ---------- Times ----------

object Times {
    private fun zoned(ms: Long) = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())

    fun clock(ms: Long, h24: Boolean, seconds: Boolean = false): String {
        val p = if (h24) (if (seconds) "HH:mm:ss" else "HH:mm") else (if (seconds) "h:mm:ss a" else "h:mm a")
        return zoned(ms).format(DateTimeFormatter.ofPattern(p, Locale.getDefault()))
    }

    private fun shortDate(ms: Long) = zoned(ms).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.SHORT).withLocale(Locale.getDefault()))
    private fun longDate(ms: Long) = zoned(ms).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault()))

    /** A message's time: "14:05", "Yesterday 14:05" or "3/12/26 14:05". */
    fun message(ctx: Context, ms: Long, h24: Boolean): String {
        val d = zoned(ms).toLocalDate()
        val today = LocalDate.now()
        return when (d) {
            today -> clock(ms, h24)
            today.minusDays(1) -> ctx.getString(R.string.yesterday_at, clock(ms, h24))
            else -> "${shortDate(ms)} ${clock(ms, h24)}"
        }
    }

    /** The day line between messages: "Today", "Yesterday", "Monday 3 March 2026". */
    fun day(ctx: Context, ms: Long): String {
        val d = zoned(ms).toLocalDate()
        val today = LocalDate.now()
        return when (d) {
            today -> ctx.getString(R.string.today)
            today.minusDays(1) -> ctx.getString(R.string.yesterday)
            else -> zoned(ms).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.getDefault()))
        }
    }

    fun date(ms: Long): String = longDate(ms)

    /** When an own status goes away: [minutes] from [now], [TODAY] at the end of the day, [KEPT] as it was set [before], 0 never (0). */
    fun statusEnd(minutes: Int, now: Long, before: Long, zone: ZoneId = ZoneId.systemDefault()): Long = when (minutes) {
        0 -> 0L
        KEPT -> before
        TODAY -> Instant.ofEpochMilli(now).atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        else -> now + minutes * 60_000L
    }

    const val KEPT = -1
    const val TODAY = 1440

    fun sameDay(a: Long, b: Long) = zoned(a).toLocalDate() == zoned(b).toLocalDate()

    /** A <t:…> timestamp in its style (t T d D f F R). */
    fun stamp(ctx: Context, secs: Long, style: Char, h24: Boolean): String {
        val ms = secs * 1000
        return when (style) {
            't' -> clock(ms, h24)
            'T' -> clock(ms, h24, true)
            'd' -> shortDate(ms)
            'D' -> longDate(ms)
            'F' -> "${zoned(ms).format(DateTimeFormatter.ofPattern("EEEE", Locale.getDefault()))} ${longDate(ms)} ${clock(ms, h24)}"
            'R' -> relative(ctx, ms)
            else -> "${longDate(ms)} ${clock(ms, h24)}"
        }
    }

    /** "in 3 hours", "5 minutes ago". */
    fun relative(ctx: Context, ms: Long): String {
        val diff = (ms - System.currentTimeMillis()) / 1000
        val a = kotlin.math.abs(diff)
        val (n, unit) = when {
            a < 60 -> a to 0
            a < 3600 -> a / 60 to 1
            a < 86_400 -> a / 3600 to 2
            a < 30 * 86_400 -> a / 86_400 to 3
            a < 365 * 86_400 -> a / (30 * 86_400) to 4
            else -> a / (365 * 86_400) to 5
        }
        val future = diff > 0
        val ids = when (unit) {
            0 -> if (future) R.string.in_seconds_one to R.string.in_seconds_other else R.string.seconds_ago_one to R.string.seconds_ago_other
            1 -> if (future) R.string.in_minutes_one to R.string.in_minutes_other else R.string.minutes_ago_one to R.string.minutes_ago_other
            2 -> if (future) R.string.in_hours_one to R.string.in_hours_other else R.string.hours_ago_one to R.string.hours_ago_other
            3 -> if (future) R.string.in_days_one to R.string.in_days_other else R.string.days_ago_one to R.string.days_ago_other
            4 -> if (future) R.string.in_months_one to R.string.in_months_other else R.string.months_ago_one to R.string.months_ago_other
            else -> if (future) R.string.in_years_one to R.string.in_years_other else R.string.years_ago_one to R.string.years_ago_other
        }
        return ctx.pl(n, ids.first, ids.second)
    }
}

// ---------- Opening things ----------

/** Opens [url] in the browser (or the app that handles it). */
fun openUrl(context: Context, url: String) {
    try {
        AppLock.expectReturn()
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (_: ActivityNotFoundException) {
    } catch (_: SecurityException) {
    }
}

fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("FluxCtrl", text).apply { description.extras = android.os.PersistableBundle().apply { putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE, true) } })
    context.toast(R.string.copied)
}

/**
 * A link to your Fluxer server's web app (…/channels/<community or @me>/<channel>[/<message>]) or an invite
 * (…/invite/<code>, the server's invite address) as a FluxCtrl target, or null for other links.
 */
fun linkTarget(link: String): String? {
    val inst = com.vknxworks.fluxctrl.FluxCtrlApp.instance?.container?.session?.value?.ep ?: return null
    val bases = listOf(inst.webapp, inst.origin, inst.invite).filter { it.isNotEmpty() }
    val base = bases.firstOrNull { link.startsWith("$it/") } ?: return null
    val parts = link.removePrefix(base).trimStart('/').split('/', '?', '#')
    if (base == inst.invite && inst.invite != inst.origin && inst.invite != inst.webapp) parts.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { return "invite/$it" }
    when (parts.firstOrNull()) {
        "channels" -> {
            parts.getOrNull(2)?.toLongOrNull()?.let { c -> return "channel/$c" + (parts.getOrNull(3)?.toLongOrNull()?.let { "/$it" } ?: "") }
            parts.getOrNull(1)?.toLongOrNull()?.let { return "guild/$it" }
        }
        "invite" -> parts.getOrNull(1)?.takeIf { it.isNotEmpty() }?.let { return "invite/$it" }
        "users" -> parts.getOrNull(1)?.toLongOrNull()?.let { return "profile/$it" }
    }
    return null
}

/** Whether pictures load by themselves now ("Load pictures": always, not on mobile data, on tap). */
fun autoLoad(context: Context): Boolean = when (context.container.settings.settings.value.loadMedia) {
    LoadMedia.TAP -> false
    LoadMedia.WIFI -> context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered != true
    LoadMedia.ALWAYS -> true
}

// ---------- Pictures ----------

/** A picture from the server (loaded and cached by Images); [placeholder] shows until it's there. */
@Composable
fun RemoteImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    maxPx: Int = 512,
    contentDescription: String? = null,
    placeholder: Color = PulseColors.Tile,
) {
    val c = LocalContext.current.container
    var bmp by remember(url, maxPx) { mutableStateOf<Bitmap?>(url?.let { c.images.cached(it, maxPx) }) }
    LaunchedEffect(url, maxPx) {
        if (url != null && bmp == null) bmp = c.images.load(url, maxPx)
    }
    val b = bmp
    if (b != null) {
        Image(b.asImageBitmap(), contentDescription, modifier, contentScale = contentScale)
    } else {
        Box(modifier.background(placeholder))
    }
}

/** Someone's picture, round, with their status as a dot when given. */
@Composable
fun UserAvatar(user: User, size: Dp, status: String? = null, modifier: Modifier = Modifier) {
    val s = session()
    val px = (size.value * 2).toInt().coerceIn(32, 256)
    Box(modifier.size(size)) {
        val url = s?.let { avatarUrl(it.ep, user, if (px > 128) 256 else 128) }
        if (url != null) RemoteImage(url, Modifier.size(size).clip(CircleShape), maxPx = px)
        else Box(Modifier.size(size).clip(CircleShape).background(PulseColors.Tile), contentAlignment = Alignment.Center) {
            // No picture: the initials, as FluxCtrl for Linux shows them.
            Text(initials(user.displayName()).take(2).uppercase(), style = if (size < 36.dp) MaterialTheme.typography.labelSmall else MaterialTheme.typography.labelLarge, color = CtrlColors.AccentText, maxLines = textLines(1))
        }
        if (status != null) {
            val d = (size.value * 0.32f).coerceAtLeast(10f).dp
            Box(
                Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(d).clip(CircleShape)
                    .background(CtrlColors.Background).padding(2.dp).clip(CircleShape).background(statusColor(status)),
            )
        }
    }
}

/** A server's icon, or its initials on a tile. */
@Composable
fun GuildIcon(id: Long, name: String, icon: String?, size: Dp) {
    val s = session()
    val shape = RoundedCornerShape(size * 0.3f)
    if (icon != null && s != null) {
        RemoteImage(guildIconUrl(s.ep, id, icon, 128), Modifier.size(size).clip(shape), maxPx = 128)
    } else {
        Box(Modifier.size(size).clip(shape).background(PulseColors.Tile), contentAlignment = Alignment.Center) {
            Text(initials(name), style = MaterialTheme.typography.labelLarge, color = CtrlColors.Text, maxLines = textLines(1))
        }
    }
}

fun initials(name: String): String = name.split(' ', '-', '_').filter { it.isNotEmpty() }.take(3).joinToString("") { it.substring(0, Character.charCount(it.codePointAt(0))) }.ifEmpty { "?" }

/** A red count of mentions (hidden at 0). */
@Composable
fun CountBadge(n: Int, modifier: Modifier = Modifier) {
    if (n <= 0) return
    // Round for one digit at every text size: at least as wide as it is high.
    val side = with(androidx.compose.ui.platform.LocalDensity.current) { 16.sp.toDp() } + 6.dp
    Box(
        modifier.widthIn(min = side).clip(RoundedCornerShape(50)).background(Color(0xFFF23F43)).padding(horizontal = 5.dp, vertical = 3.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (n > 99) "99+" else n.toString(), color = Color.White, fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold, maxLines = textLines(1), overflow = TextOverflow.Clip)
    }
}

/** A small tag ("APP", "WEBHOOK", "18+"). */
@Composable
fun Chip(text: String, color: Color = PulseColors.Tile, ink: Color = CtrlColors.Text, modifier: Modifier = Modifier) {
    Text(
        text, style = MaterialTheme.typography.labelSmall, color = ink, maxLines = textLines(1), overflow = TextOverflow.Ellipsis,
        modifier = modifier.clip(RoundedCornerShape(6.dp)).background(color).border(1.dp, CtrlColors.Outline, RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

/** The icon for a channel type. */
fun channelIcon(c: Channel?): ImageVector = when (c?.kind) {
    ChannelType.ANNOUNCEMENT -> Icons.Outlined.Campaign
    ChannelType.VOICE -> Icons.Outlined.VolumeUp
    ChannelType.STAGE -> Icons.Outlined.Podcasts
    ChannelType.FORUM, ChannelType.MEDIA -> Icons.Outlined.Forum
    ChannelType.ANNOUNCEMENT_THREAD, ChannelType.PUBLIC_THREAD, ChannelType.PRIVATE_THREAD -> Icons.Outlined.AccountTree
    ChannelType.DM -> Icons.Outlined.Person
    ChannelType.GROUP_DM -> Icons.Outlined.Groups
    ChannelType.LINK -> Icons.Outlined.Link
    ChannelType.NOTES -> Icons.Outlined.EditNote
    null -> Icons.AutoMirrored.Outlined.Chat
    else -> Icons.Outlined.Tag
}

@Composable
fun SmallIcon(v: ImageVector, tint: Color = CtrlColors.Muted, size: Dp = 18.dp) = Icon(v, null, Modifier.size(size), tint = tint)
