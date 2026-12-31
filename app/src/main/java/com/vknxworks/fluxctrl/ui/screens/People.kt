package com.vknxworks.fluxctrl.ui.screens

import com.vknxworks.fluxctrl.ui.components.keyboardOnItsSide
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.*
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.components.CtrlBottomSheet
import com.vknxworks.fluxctrl.ui.components.CtrlButton
import com.vknxworks.fluxctrl.ui.components.CtrlTextField
import com.vknxworks.fluxctrl.ui.components.Group
import com.vknxworks.fluxctrl.ui.components.ListRow
import com.vknxworks.fluxctrl.ui.components.MessageView
import com.vknxworks.fluxctrl.ui.components.NameDialog
import com.vknxworks.fluxctrl.ui.components.ScreenTopBar
import com.vknxworks.fluxctrl.ui.components.ConfirmDialog
import com.vknxworks.fluxctrl.ui.humanize
import com.vknxworks.fluxctrl.ui.nav.ChatRoute
import com.vknxworks.fluxctrl.ui.nav.GuildRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.pl
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.statusName
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.tick
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Friends, as FluxCtrl for Linux lists them: requests to accept or decline, friends, waiting requests, blocked people. */
@Composable
fun FriendsScreen() {
    val s = session() ?: return
    s.tick()
    val ctx = LocalContext.current
    val texts = LocalResources.current
    val nav = LocalNavigator.current
    val st = s.store
    var adding by remember { mutableStateOf(false) }
    fun act(user: Long, accept: Boolean, done: Int) {
        s.scope.launch {
            runCatching { if (accept) s.rest.putRelationship(user) else s.rest.removeRelationship(user) }
                .onSuccess { ctx.toast(done) }.onFailure { ctx.toast(ctx.humanize(it)) }
        }
    }
    val rels = st.relationships.values.sortedWith(compareBy({ st.statusOf(it.id) == "offline" }, { st.displayName(null, it.id).lowercase() }))
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.friends)) {
            com.vknxworks.fluxctrl.ui.components.CtrlSquareButton(Icons.Outlined.PersonAdd, stringResource(R.string.add_friend), onClick = { adding = true })
        }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding(), contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 24.dp)) {
            if (rels.isEmpty()) item {
                MessageView(Icons.Outlined.Groups, stringResource(R.string.no_friends), stringResource(R.string.no_friends_sub), actionLabel = stringResource(R.string.add_friend), onAction = { adding = true })
            }
            for ((kind, title) in listOf(3 to R.string.friend_requests, 1 to R.string.friends, 4 to R.string.waiting_answer, 2 to R.string.blocked)) {
                val list = rels.filter { it.kind == kind }
                if (list.isEmpty()) continue
                item(key = "g$kind") {
                    Group("${stringResource(title)} · ${list.size}") {
                        list.forEachIndexed { i, r ->
                            val user = st.user(r.id) ?: User(id = r.id)
                            val status = st.statusOf(r.id)
                            ListRow(
                                st.displayName(null, r.id),
                                subtitle = when (kind) {
                                    1 -> ctx.statusName(status)
                                    3 -> stringResource(R.string.wants_friend)
                                    4 -> stringResource(R.string.request_sent)
                                    else -> stringResource(R.string.blocked)
                                },
                                leading = { UserAvatar(user, 36.dp, if (kind == 1) status else null) },
                                divider = i > 0,
                                onClick = { nav.navigate(ProfileRoute(r.id)) },
                                trailing = {
                                    Row {
                                        when (kind) {
                                            1 -> SmallAction(Icons.AutoMirrored.Outlined.Chat, stringResource(R.string.message_verb)) { s.scope.launch { openDm(s, ctx, r.id)?.let { nav.navigate(ChatRoute(it)) } } }
                                            3 -> {
                                                SmallAction(Icons.Outlined.Close, stringResource(R.string.decline)) { act(r.id, false, R.string.request_declined) }
                                                SmallAction(Icons.Outlined.Check, stringResource(R.string.accept)) { act(r.id, true, R.string.friends_now) }
                                            }
                                            4 -> SmallAction(Icons.Outlined.Close, stringResource(R.string.cancel_request)) { act(r.id, false, R.string.request_cancelled) }
                                            else -> SmallAction(Icons.Outlined.Undo, stringResource(R.string.unblock)) { act(r.id, false, R.string.unblocked) }
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
    if (adding) NameDialog(stringResource(R.string.add_friend), "", stringResource(R.string.send_request), onDismiss = { adding = false }) { name ->
        adding = false
        if (name.isBlank()) return@NameDialog
        s.scope.launch {
            runCatching { s.rest.addFriend(name.trim()) }.onSuccess { ctx.toast(R.string.friend_request_sent) }.onFailure { e ->
                ctx.toast(if (e is ApiError.Http && e.status == 404) texts.getString(R.string.no_such_username) else ctx.humanize(e))
            }
        }
    }
}

@Composable
fun SmallAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    Icon(icon, label, Modifier.size(40.dp).clip(CircleShape).clickable(onClick = onClick).padding(8.dp), tint = CtrlColors.Text)
}

/**
 * Choose people: your friends first, then everyone FluxCtrl has seen (as Linux's picker), with search; [onPick] gets the
 * chosen ones.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PeoplePicker(s: Session, title: String, exclude: Set<Long> = emptySet(), button: String = stringResource(R.string.start), onDismiss: () -> Unit, onPick: (List<Long>) -> Unit) {
    val st = s.store
    var q by remember { mutableStateOf("") }
    val chosen = remember { mutableStateListOf<Long>() }
    val people = remember {
        val friends = st.relationships.values.filter { it.kind == 1 }.map { it.id }.sortedBy { st.displayName(null, it).lowercase() }
        val others = st.users.keys.filter { it != s.me() && it !in friends }.sortedBy { st.displayName(null, it).lowercase() }
        (friends + others).filter { it !in exclude && st.users[it]?.bot != true }.take(300)
    }
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().height(560.dp).navigationBarsPadding().padding(horizontal = 12.dp)) {
            if (!keyboardOnItsSide()) Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp))
            CtrlTextField(q, { q = it }, Modifier.fillMaxWidth(), placeholder = { Text(stringResource(R.string.search)) }, leadingIcon = { Icon(Icons.Outlined.Search, null) }, singleLine = true)
            val shown = people.filter { q.isBlank() || st.displayName(null, it).lowercase().contains(q.lowercase()) || st.user(it)?.username?.contains(q.lowercase()) == true }
            LazyColumn(Modifier.weight(1f)) {
                if (shown.isEmpty()) item { MessageView(Icons.Outlined.Groups, stringResource(R.string.nobody_found), null) }
                items(shown, key = { it }) { u ->
                    val user = st.user(u) ?: User(id = u)
                    Row(Modifier.fillMaxWidth().clickable { if (u in chosen) chosen.remove(u) else chosen.add(u) }.padding(vertical = 6.dp, horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        UserAvatar(user, 36.dp)
                        Spacer(Modifier.size(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(st.displayName(null, u), style = MaterialTheme.typography.bodyLarge)
                            Text(user.tag(), style = MaterialTheme.typography.labelSmall, color = CtrlColors.Muted)
                        }
                        Checkbox(u in chosen, { if (it) chosen.add(u) else chosen.remove(u) }, colors = CheckboxDefaults.colors(checkedColor = CtrlColors.Accent))
                    }
                }
            }
            CtrlButton(button, { onPick(chosen.toList()) }, Modifier.fillMaxWidth().padding(vertical = 8.dp), enabled = chosen.isNotEmpty())
        }
    }
}

/** A new direct message (one person) or group (several). */
@Composable
fun NewChatSheet(s: Session, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    PeoplePicker(s, stringResource(R.string.new_message_title), onDismiss = onDismiss) { ids ->
        onDismiss()
        s.scope.launch {
            if (ids.size == 1) {
                openDm(s, ctx, ids[0])?.let { nav.navigate(ChatRoute(it)) }
                return@launch
            }
            runCatching { s.rest.openGroup(ids) }.onSuccess { j ->
                s.applyLocal("CHANNEL_CREATE", j)
                j.idOf("id")?.let { nav.navigate(ChatRoute(it)) }
            }.onFailure { ctx.toast(ctx.humanize(it)) }
        }
    }
}

/** The code of an invite link ("https://…/invite/abc", "…/abc" or just "abc"). */
fun inviteCode(input: String): String = input.trim().trimEnd('/').substringAfterLast('/').substringBefore('?').substringBefore('#')

/** Shows what an invite leads to and joins it (a link or a code). */
@Composable
fun JoinInvite(s: Session, initial: String?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val nav = LocalNavigator.current
    var code by remember { mutableStateOf(initial?.let { inviteCode(it) }) }
    var preview by remember { mutableStateOf<Pair<String, Long?>?>(null) }
    if (code == null) {
        NameDialog(stringResource(R.string.join_community), "", stringResource(R.string.continue_), max = 2000, onDismiss = onDismiss) { text ->
            if (text.isBlank()) onDismiss() else code = inviteCode(text)
        }
        return
    }
    val c = code!!
    androidx.compose.runtime.LaunchedEffect(c) {
        runCatching { s.rest.invite(c) }.onSuccess { v ->
            val name = v["guild"]["name"].str() ?: v["channel"]["name"].str() ?: "?"
            preview = name to (v["member_count"].long() ?: v["approximate_member_count"].long())
        }.onFailure {
            ctx.toast(ctx.humanize(it))
            onDismiss()
        }
    }
    val p = preview ?: return
    ConfirmDialog(stringResource(R.string.join_q, p.first), p.second?.let { ctx.pl(it, R.string.n_members_one, R.string.n_members_other) } ?: "", stringResource(R.string.join), onDismiss) {
        onDismiss()
        s.scope.launch {
            runCatching { s.rest.acceptInvite(c) }.onSuccess { v ->
                ctx.toast(R.string.joined)
                val g = v["guild"].idOf("id") ?: v.idOf("guild_id")
                val ch = v["channel"].idOf("id")
                delay(800)
                when {
                    g != null && s.store.guilds.containsKey(g) -> nav.navigate(GuildRoute(g))
                    g == null && ch != null -> nav.navigate(ChatRoute(ch))
                }
            }.onFailure { ctx.toast(ctx.humanize(it)) }
        }
    }
}
