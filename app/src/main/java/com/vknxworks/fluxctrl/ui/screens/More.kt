package com.vknxworks.fluxctrl.ui.screens

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.EventBusy
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Terminal
import androidx.compose.material.icons.outlined.VolumeOff
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.ChannelOverride
import com.vknxworks.fluxctrl.data.flux.DJson
import com.vknxworks.fluxctrl.data.flux.Profile
import com.vknxworks.fluxctrl.data.flux.Snowflake
import com.vknxworks.fluxctrl.data.flux.UserGuildSettings
import com.vknxworks.fluxctrl.data.flux.bannerUrl
import com.vknxworks.fluxctrl.data.flux.guildSettings
import com.vknxworks.fluxctrl.data.flux.jsonOf
import com.vknxworks.fluxctrl.data.flux.muteActive
import com.vknxworks.fluxctrl.data.flux.parseTimeMs
import com.vknxworks.fluxctrl.data.flux.profile
import com.vknxworks.fluxctrl.data.flux.toJson
import com.vknxworks.fluxctrl.ui.Times
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.chat.RichText
import com.vknxworks.fluxctrl.ui.components.ChoiceSheet
import com.vknxworks.fluxctrl.ui.components.CtrlBottomSheet
import com.vknxworks.fluxctrl.ui.components.CtrlTextField
import com.vknxworks.fluxctrl.ui.components.ErrorView
import com.vknxworks.fluxctrl.ui.components.Group
import com.vknxworks.fluxctrl.ui.components.GroupChoice
import com.vknxworks.fluxctrl.ui.components.GroupRow
import com.vknxworks.fluxctrl.ui.components.GroupSwitch
import com.vknxworks.fluxctrl.ui.components.ListRow
import com.vknxworks.fluxctrl.ui.components.LoadingView
import com.vknxworks.fluxctrl.ui.components.MessageView
import com.vknxworks.fluxctrl.ui.components.PillButton
import com.vknxworks.fluxctrl.ui.components.ScreenTopBar
import com.vknxworks.fluxctrl.ui.components.SectionLabel
import com.vknxworks.fluxctrl.ui.roleColor
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.NotifyGuildRoute
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.theme.PulseColors
import com.vknxworks.fluxctrl.ui.theme.glass
import com.vknxworks.fluxctrl.ui.tick
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.time.Instant

/**
 * Someone's profile: picture and banner colour, names, status and activity, pronouns, bio, their roles in this server,
 * since when they're a member, mutual servers, and a button to message them.
 */
@Composable
fun ProfileScreen(user: Long, guild: Long?) {
    val s = session() ?: return
    s.tick()
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val nav = LocalNavigator.current
    val st = s.store
    var profile by remember { mutableStateOf<Profile?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(user, guild) {
        runCatching { s.rest.profile(user, guild) }.onSuccess { profile = it }.onFailure { error = ctx.humanize(it) }
        loaded = true
    }
    val u = profile?.user ?: st.user(user) ?: com.vknxworks.fluxctrl.data.flux.User(id = user)
    val extra = profile?.userProfile
    val gextra = profile?.guildMemberProfile
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(st.displayName(guild, user))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            // Banner: their colour (or picture).
            Box(Modifier.fillMaxWidth().padding(horizontal = Gutter).height(96.dp).clip(RoundedCornerShape(22.dp)).background((gextra?.accentColor ?: extra?.accentColor ?: u.accentColor)?.let { roleColor(it) } ?: PulseColors.Tile)) {
                (extra?.banner ?: u.banner)?.let { h -> com.vknxworks.fluxctrl.ui.RemoteImage(bannerUrl(s.ep, u.id, h), Modifier.fillMaxSize(), maxPx = 600) }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = Gutter + 12.dp).offset(y = (-28).dp), verticalAlignment = Alignment.Bottom) {
                Box(Modifier.background(CtrlColors.Background, CircleShape).padding(4.dp)) { UserAvatar(u, 80.dp, st.statusOf(u.id)) }
            }
            Column(Modifier.padding(horizontal = Gutter + 4.dp).offset(y = (-20).dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(st.displayName(guild, u.id), style = MaterialTheme.typography.headlineSmall)
                Text(u.tag(), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
                (gextra?.pronouns ?: extra?.pronouns)?.takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = CtrlColors.Muted) }
            }
            st.presence(u.id)?.let { p ->
                Column(Modifier.padding(horizontal = Gutter + 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    p.customStatus()?.let { cs ->
                        val emoji = cs.emoji?.takeIf { it.id == null }?.name.orEmpty()
                        Text("$emoji ${cs.state.orEmpty()}".trim(), style = MaterialTheme.typography.bodyMedium)
                    }
                    p.activity()?.let { a ->
                        val what = when (a.kind) {
                            0 -> texts.getString(R.string.playing, a.name)
                            1 -> texts.getString(R.string.streaming, a.name)
                            2 -> texts.getString(R.string.listening, a.name)
                            3 -> texts.getString(R.string.watching, a.name)
                            5 -> texts.getString(R.string.competing, a.name)
                            else -> a.name
                        }
                        Text(listOfNotNull(what, a.details, a.state).joinToString("\n"), style = MaterialTheme.typography.bodyMedium, color = CtrlColors.Muted)
                    }
                }
            }
            if (!loaded) LoadingView()
            error?.let { Text(it, color = CtrlColors.Error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = Gutter + 4.dp, vertical = 6.dp)) }
            val bio = gextra?.bio?.takeIf { it.isNotEmpty() } ?: extra?.bio?.takeIf { it.isNotEmpty() }
            if (bio != null) Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 8.dp).glass(RoundedCornerShape(22.dp)).padding(16.dp)) {
                SectionLabel(stringResource(R.string.about_me))
                Spacer(Modifier.size(6.dp))
                RichText(bio, s, guild, style = MaterialTheme.typography.bodyMedium)
            }
            if (guild != null) {
                val roles = st.memberRoles(guild, u.id).filter { it.id != guild }
                if (roles.isNotEmpty()) {
                    SectionLabel(stringResource(R.string.roles), Modifier.padding(start = Gutter + 16.dp, top = 10.dp, bottom = 6.dp))
                    FlowRow(Modifier.padding(horizontal = Gutter), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (r in roles) Row(Modifier.clip(RoundedCornerShape(10.dp)).background(PulseColors.Tile).padding(horizontal = 10.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(CircleShape).background(if (r.colour() != 0L) roleColor(r.colour()) else CtrlColors.Muted))
                            Spacer(Modifier.width(6.dp))
                            Text(r.name, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            Group {
                GroupRow(stringResource(R.string.fluxer_member_since), Times.date(Snowflake.timeMs(u.id)), Icons.Outlined.CalendarMonth)
                parseTimeMs(profile?.guildMember?.joinedAt)?.let { GroupRow(stringResource(R.string.server_member_since), Times.date(it), Icons.Outlined.Home) }
                val mutual = profile?.mutualGuilds?.mapNotNull { st.guilds[it.id]?.name } ?: emptyList()
                if (mutual.isNotEmpty()) GroupRow(stringResource(R.string.mutual_communities), mutual.joinToString(", "), Icons.Outlined.Groups)
                val friends = profile?.mutualFriends?.map { it.displayName() } ?: emptyList()
                if (friends.isNotEmpty()) GroupRow(stringResource(R.string.mutual_friends), friends.joinToString(", "), Icons.Outlined.People)
            }
            if (u.id != s.me()) {
                val rel = st.relationships[u.id]?.kind ?: 0
                var noteEdit by remember { mutableStateOf(false) }
                var blockAsk by remember { mutableStateOf(false) }
                var removeAsk by remember { mutableStateOf(false) }
                fun relation(put: Boolean, type: Int?, done: Int) {
                    s.scope.launch { runCatching { if (put) s.rest.putRelationship(u.id, type) else s.rest.removeRelationship(u.id) }.onSuccess { ctx.toast(done) }.onFailure { ctx.toast(ctx.humanize(it)) } }
                }
                Group(stringResource(R.string.your_note)) {
                    GroupRow(st.notes[u.id]?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.add_note), icon = Icons.Outlined.EditNote, onClick = { noteEdit = true })
                }
                Group {
                    GroupRow(stringResource(R.string.message_verb), icon = Icons.AutoMirrored.Outlined.Chat, onClick = { s.scope.launch { openDm(s, ctx, user)?.let { nav.navigate(ChatRoute(it)) } } })
                    if (s.ep.voice) GroupRow(stringResource(R.string.call), icon = Icons.Outlined.Call, onClick = { s.scope.launch { openDm(s, ctx, user)?.let { ctx.container.calls.join(s, it) } } })
                    when (rel) {
                        0 -> GroupRow(stringResource(R.string.add_friend), icon = Icons.Outlined.PersonAdd, onClick = { relation(true, null, R.string.friend_request_sent) })
                        3 -> GroupRow(stringResource(R.string.accept_friend), icon = Icons.Outlined.PersonAdd, onClick = { relation(true, null, R.string.friends_now) })
                        4 -> GroupRow(stringResource(R.string.cancel_request), icon = Icons.Outlined.PersonRemove, onClick = { relation(false, null, R.string.request_cancelled) })
                        1 -> GroupRow(stringResource(R.string.remove_friend), icon = Icons.Outlined.PersonRemove, onClick = { removeAsk = true })
                    }
                    if (rel == 2) GroupRow(stringResource(R.string.unblock), icon = Icons.Outlined.Undo, onClick = { relation(false, null, R.string.unblocked) })
                    else GroupRow(stringResource(R.string.block), icon = Icons.Outlined.Block, iconTint = CtrlColors.Error, titleColor = CtrlColors.Error, onClick = { blockAsk = true })
                }
                if (noteEdit) NameDialog(stringResource(R.string.your_note), st.notes[u.id].orEmpty(), max = 256, mayBeEmpty = true, onDismiss = { noteEdit = false }) { text ->
                    noteEdit = false
                    s.scope.launch { runCatching { s.rest.setNote(u.id, text.trim()) }.onSuccess { st.notes[u.id] = text.trim(); s.emit(Change.Settings) }.onFailure { ctx.toast(ctx.humanize(it)) } }
                }
                if (removeAsk) ConfirmDialog(stringResource(R.string.remove_friend_q), stringResource(R.string.remove_friend_body), stringResource(R.string.remove_friend), { removeAsk = false }) {
                    removeAsk = false
                    relation(false, null, R.string.friend_removed)
                }
                if (blockAsk) ConfirmDialog(stringResource(R.string.block_q), stringResource(R.string.block_body), stringResource(R.string.block), { blockAsk = false }) {
                    blockAsk = false
                    relation(true, 2, R.string.blocked_done)
                }
            }
        }
    }
}

// ------------------------------------------------------------------ notification settings

/** Mute lengths in minutes (0: until turned back on). */
private val muteLengths = listOf(15 to R.string.for_15m, 60 to R.string.for_1h, 180 to R.string.for_3h, 480 to R.string.for_8h, 1440 to R.string.for_24h, 0 to R.string.until_back_on)

/** A mute's length as Fluxer takes it (as FluxCtrl for Linux sends it); null: until turned back on. */
private fun muteConfig(minutes: Int): Map<String, Any?>? =
    if (minutes == 0) null
    else mapOf("end_time" to (System.currentTimeMillis() / 1000 + minutes * 60L) * 1000, "selected_time_window" to minutes * 60)

/** Every channel override of [guild] with [channel]'s changed by [change] (Fluxer takes the whole map, as on Linux). */
private fun overrides(st: Store, guild: Long?, channel: Long, change: Map<String, Any?>): Map<String, Any?> {
    val out = LinkedHashMap<String, Any?>()
    val list = st.guildSettings[guild]?.channelOverrides ?: emptyList()
    fun of(o: ChannelOverride) = linkedMapOf<String, Any?>(
        "collapsed" to o.collapsed, "message_notifications" to o.messageNotifications, "muted" to o.muted,
        "mute_config" to o.muteConfig?.let { m -> mapOf("end_time" to m.endTime?.let { it.toLongOrNull() ?: parseTimeMs(it) }, "selected_time_window" to m.selectedTimeWindow) },
    )
    for (o in list) out[o.channelId.toString()] = of(o)
    val cur = list.firstOrNull { it.channelId == channel } ?: ChannelOverride(channelId = channel)
    out[channel.toString()] = of(cur) + change
    return out
}

/** Changes your notification settings (on the server, so they hold everywhere). */
private fun save(s: Session, ctx: android.content.Context, guild: Long?, body: Map<String, Any?>) {
    s.scope.launch {
        runCatching { s.rest.guildSettings(guild, toJson(body)) }
            .onSuccess { s.applyLocal("USER_GUILD_SETTINGS_UPDATE", it) }
            .onFailure { ctx.toast(ctx.humanize(it)) }
    }
}

@Composable
private fun levels(withDefault: Boolean): List<Pair<Int, String>> = buildList {
    add(0 to stringResource(R.string.all_messages))
    add(1 to stringResource(R.string.only_mentions))
    add(2 to stringResource(R.string.nothing))
    if (withDefault) add(3 to stringResource(R.string.use_server_setting))
}

@Composable
private fun MuteGroup(title: String, muted: Boolean, until: Long?, onMute: (Int) -> Unit, onUnmute: () -> Unit) {
    val ctx = LocalContext.current
    var choose by remember { mutableStateOf(false) }
    Group(stringResource(R.string.mute), footer = stringResource(R.string.mute_footer)) {
        GroupRow(
            if (muted) stringResource(R.string.unmute) else title,
            when {
                muted && until != null -> stringResource(R.string.muted_until, Times.message(ctx, until, true))
                muted -> stringResource(R.string.muted)
                else -> null
            },
            Icons.Outlined.VolumeOff,
            onClick = { if (muted) onUnmute() else choose = true },
        )
    }
    if (choose) ChoiceSheet(title, muteLengths.map { it.first to stringResource(it.second) }, null, onDismiss = { choose = false }) { choose = false; onMute(it) }
}

/** A server's notification settings (null: your DM settings). */
@Composable
fun NotifyGuildScreen(guild: Long?) {
    val s = session() ?: return
    s.tick()
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val st = s.store
    val set = st.guildSettings[guild] ?: UserGuildSettings(guildId = guild)
    val name = guild?.let { st.guilds[it]?.name } ?: stringResource(R.string.direct_messages)
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(name)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (guild != null) {
                val level = if (set.messageNotifications == 3) st.guilds[guild]?.defaultNotifications ?: 0 else set.messageNotifications
                Group(stringResource(R.string.notify_me_about), footer = stringResource(R.string.notify_footer)) {
                    GroupChoice(stringResource(R.string.messages), levels(false), level, Icons.Outlined.NotificationsNone) { save(s, ctx, guild, mapOf("message_notifications" to it)) }
                    GroupSwitch(stringResource(R.string.suppress_everyone), checked = set.suppressEveryone, icon = Icons.Outlined.AlternateEmail) { save(s, ctx, guild, mapOf("suppress_everyone" to it)) }
                    GroupSwitch(stringResource(R.string.suppress_roles), checked = set.suppressRoles, icon = Icons.Outlined.Groups) { save(s, ctx, guild, mapOf("suppress_roles" to it)) }
                    GroupSwitch(stringResource(R.string.push_notifications), stringResource(R.string.push_notifications_sub), checked = set.mobilePush, icon = Icons.Outlined.PhoneAndroid) { save(s, ctx, guild, mapOf("mobile_push" to it)) }
                }
            }
            val muted = muteActive(set.muted, set.muteConfig, System.currentTimeMillis())
            MuteGroup(
                stringResource(if (guild != null) R.string.mute_server else R.string.mute_all_dms), muted, parseTimeMs(set.muteConfig?.endTime)?.takeIf { muted },
                onMute = { save(s, ctx, guild, mapOf("muted" to true, "mute_config" to muteConfig(it))); nav.back() },
                onUnmute = { save(s, ctx, guild, mapOf("muted" to false, "mute_config" to null)); nav.back() },
            )
        }
    }
}

/** A channel's (or DM's) own notification settings. */
@Composable
fun NotifyChannelScreen(channel: Long) {
    val s = session() ?: return
    s.tick()
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    val st = s.store
    val ch = st.channels[channel]
    val guild = ch?.guildId
    val private = ch?.isPrivate() == true
    val ov = st.guildSettings[guild]?.channelOverrides?.firstOrNull { it.channelId == channel } ?: ChannelOverride(channelId = channel)
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(if (private) st.channelName(channel) else "#${st.channelName(channel)}")
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            if (!private) Group(stringResource(R.string.notify_me_about)) {
                GroupChoice(stringResource(R.string.messages), levels(true), ov.messageNotifications, Icons.Outlined.NotificationsNone) {
                    save(s, ctx, guild, mapOf("channel_overrides" to overrides(st, guild, channel, mapOf("message_notifications" to it))))
                }
            }
            val muted = muteActive(ov.muted, ov.muteConfig, System.currentTimeMillis())
            MuteGroup(
                stringResource(if (private) R.string.mute_conversation else R.string.mute_channel), muted, null,
                onMute = { save(s, ctx, guild, mapOf("channel_overrides" to overrides(st, guild, channel, mapOf("muted" to true, "mute_config" to muteConfig(it))))); nav.back() },
                onUnmute = { save(s, ctx, guild, mapOf("channel_overrides" to overrides(st, guild, channel, mapOf("muted" to false, "mute_config" to null)))); nav.back() },
            )
            if (guild != null) Group {
                GroupRow(stringResource(R.string.server_notification_settings), icon = Icons.Outlined.Groups, showChevron = true, onClick = { nav.navigate(NotifyGuildRoute(guild)) })
            }
        }
    }
}
