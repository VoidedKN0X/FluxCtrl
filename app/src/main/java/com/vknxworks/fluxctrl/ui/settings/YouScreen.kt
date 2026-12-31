package com.vknxworks.fluxctrl.ui.settings

import com.vknxworks.fluxctrl.ui.components.keyboardOnItsSide
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ExperimentalMaterial3Api
import com.vknxworks.fluxctrl.ui.components.textLines
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.BugReport
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PhoneAndroid
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import com.vknxworks.fluxctrl.BuildConfig
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.UserSettings
import com.vknxworks.fluxctrl.data.flux.Snowflake
import com.vknxworks.fluxctrl.ui.UserAvatar
import com.vknxworks.fluxctrl.ui.components.ConfirmDialog
import com.vknxworks.fluxctrl.ui.components.CtrlBottomSheet
import com.vknxworks.fluxctrl.ui.components.CtrlButton
import com.vknxworks.fluxctrl.ui.components.CtrlSquareButton
import com.vknxworks.fluxctrl.ui.components.CtrlTextField
import com.vknxworks.fluxctrl.ui.components.Group
import com.vknxworks.fluxctrl.ui.components.GroupRow
import com.vknxworks.fluxctrl.ui.components.ListRow
import com.vknxworks.fluxctrl.ui.components.MenuSheet
import com.vknxworks.fluxctrl.ui.components.PillButton
import com.vknxworks.fluxctrl.ui.components.SectionLabel
import com.vknxworks.fluxctrl.ui.lock.AppLock
import com.vknxworks.fluxctrl.ui.nav.FriendsRoute
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.NotifyGuildRoute
import com.vknxworks.fluxctrl.ui.nav.ProfileRoute
import com.vknxworks.fluxctrl.ui.nav.SettingsRoute
import com.vknxworks.fluxctrl.ui.screens.Chips
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.statusColor
import com.vknxworks.fluxctrl.ui.statusName
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.CtrlType
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.tick
import com.vknxworks.fluxctrl.ui.toast
import kotlinx.coroutines.launch

private const val SPONSOR_URL = "https://github.com/sponsors/VoidedKN0X"
private const val REPO_URL = "https://github.com/VoidedKN0X/FluxCtrl"
private const val ISSUES_URL = "https://github.com/VoidedKN0X/FluxCtrl/issues"
private const val LICENCE_URL = "https://www.gnu.org/licenses/gpl-3.0.html"

private val STATUSES = listOf("online", "idle", "dnd", "invisible")

@Composable
private fun statusHint(s: String): String = stringResource(
    when (s) {
        "dnd" -> R.string.status_dnd_hint
        "invisible" -> R.string.status_invisible_hint
        "idle" -> R.string.status_idle_hint
        else -> R.string.status_online_hint
    },
)

/**
 * The You page, opened from your picture on every tab: your profile, your status (online, idle, do not disturb,
 * invisible) and custom status, friends, Settings, signing out (the server ends the session), and the About section
 * every Ctrl app ends with.
 */
@Composable
fun YouScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val s = session()
    s?.tick()
    var statusSheet by remember { mutableStateOf(false) }
    var customSheet by remember { mutableStateOf(false) }
    var signOut by remember { mutableStateOf(false) }

    fun open(url: String) {
        try {
            AppLock.expectReturn()
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = Gutter, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.Outlined.Close, stringResource(R.string.back), onClick = nav::back)
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { SectionLabel(stringResource(R.string.label_profile)) }
            Spacer(Modifier.size(44.dp))
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 24.dp)) {
            val st = s?.store
            if (s != null && st != null && st.ready) {
                Column(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    UserAvatar(st.me, 96.dp, st.status)
                    Text(st.me.displayName(), style = MaterialTheme.typography.headlineSmall, maxLines = textLines(2), overflow = TextOverflow.Ellipsis)
                    Text(st.me.tag(), style = CtrlType.Data, color = CtrlColors.Muted)
                }
                Group(stringResource(R.string.status)) {
                    ListRow(
                        context.statusName(st.status), subtitle = statusHint(st.status),
                        leading = { Box(Modifier.size(36.dp).clip(RoundedCornerShape(12.dp)).background(statusColor(st.status).copy(alpha = 0.25f)), contentAlignment = Alignment.Center) { Box(Modifier.size(14.dp).clip(CircleShape).background(statusColor(st.status))) } },
                        onClick = { statusSheet = true },
                    )
                    val cs = st.settings.customStatus
                    val csText = cs?.let { "${it.emojiName} ${it.text}".trim() }?.takeIf { it.isNotEmpty() }
                    GroupRow(stringResource(R.string.custom_status), csText ?: stringResource(R.string.set_custom_status), Icons.Outlined.EmojiEmotions, showChevron = true, onClick = { customSheet = true })
                }
                Group {
                    GroupRow(stringResource(R.string.profile), icon = Icons.Outlined.Person, showChevron = true, onClick = { nav.navigate(ProfileRoute(st.me.id)) })
                    GroupRow(stringResource(R.string.friends), icon = Icons.Outlined.Groups, showChevron = true, onClick = { nav.navigate(FriendsRoute) })
                    GroupRow(stringResource(R.string.dm_notifications), icon = Icons.AutoMirrored.Outlined.Chat, showChevron = true, onClick = { nav.navigate(NotifyGuildRoute(0)) })
                    GroupRow(stringResource(R.string.edit_on_website), stringResource(R.string.edit_on_website_sub), Icons.Outlined.OpenInBrowser, showChevron = true, onClick = { open("${s.ep.webapp.ifEmpty { s.ep.origin }}/channels/@me") })
                    GroupRow(stringResource(R.string.settings), stringResource(R.string.settings_subtitle), Icons.Outlined.Tune, showChevron = true, onClick = { nav.navigate(SettingsRoute) })
                }
                Group(footer = stringResource(R.string.sign_out_footer)) {
                    GroupRow(stringResource(R.string.sign_out), icon = Icons.AutoMirrored.Outlined.Logout, iconTint = CtrlColors.Error, titleColor = CtrlColors.Error, onClick = { signOut = true })
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 10.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(CtrlColors.Accent), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.PhoneAndroid, null, Modifier.size(30.dp), tint = CtrlColors.OnAccent)
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(stringResource(if (s == null) R.string.not_signed_in else R.string.connecting), style = MaterialTheme.typography.headlineSmall)
                }
                Group(stringResource(R.string.label_app)) {
                    GroupRow(stringResource(R.string.settings), stringResource(R.string.settings_subtitle), Icons.Outlined.Tune, showChevron = true, onClick = { nav.navigate(SettingsRoute) })
                }
            }

            Group(stringResource(R.string.group_about), footer = stringResource(R.string.terms_note)) {
                GroupRow(stringResource(R.string.bugs_title), stringResource(R.string.bugs_subtitle), Icons.Outlined.BugReport, showChevron = true, onClick = { open(ISSUES_URL) })
                GroupRow(stringResource(R.string.source_title), stringResource(R.string.source_subtitle), Icons.Outlined.Code, showChevron = true, onClick = { open(REPO_URL) })
                GroupRow(stringResource(R.string.licence_title), stringResource(R.string.licence_subtitle), Icons.Outlined.Gavel, value = "GPL-3.0", onClick = { open(LICENCE_URL) })
            }

            Column(Modifier.fillMaxWidth().padding(start = Gutter, end = Gutter, top = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                CtrlButton(stringResource(R.string.support_title), onClick = { open(SPONSOR_URL) }, icon = Icons.Outlined.FavoriteBorder, modifier = Modifier.fillMaxWidth())
                Text(stringResource(R.string.label_footer_badges).uppercase(), style = CtrlType.Label.copy(letterSpacing = 0.12.em), color = CtrlColors.Muted, textAlign = TextAlign.Center)
                Text(stringResource(R.string.about_footer, BuildConfig.VERSION_NAME), style = CtrlType.Data, color = CtrlColors.Muted, textAlign = TextAlign.Center)
            }
        }
    }
    if (s != null) {
        if (statusSheet) StatusSheet(s) { statusSheet = false }
        if (customSheet) CustomStatusSheet(s) { customSheet = false }
    }
    if (signOut) ConfirmDialog(stringResource(R.string.sign_out_q), stringResource(R.string.sign_out_body), stringResource(R.string.sign_out), { signOut = false }) {
        signOut = false
        c.appScope.launch {
            c.signOut()
            context.mainExecutor.execute { context.toast(R.string.signed_out) }
        }
    }
}

/** Choosing your status. */
@Composable
private fun StatusSheet(s: Session, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    MenuSheet(stringResource(R.string.status), onDismiss) {
        STATUSES.forEachIndexed { i, st ->
            ListRow(
                ctx.statusName(st), subtitle = statusHint(st), divider = i > 0, bold = st == s.store.status,
                leading = { Box(Modifier.size(14.dp).clip(CircleShape).background(statusColor(st))) },
                onClick = {
                    s.setStatus(st) { ctx.toast(ctx.humanize(it)) }
                    onDismiss()
                },
            )
        }
    }
}

/** Editing your custom status (text, an emoji, how long). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomStatusSheet(s: Session, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val cur = s.store.settings.customStatus ?: UserSettings.CustomStatus()
    var emoji by remember { mutableStateOf(cur.emojiName) }
    var text by remember { mutableStateOf(cur.text) }
    // A status that ends keeps its end until another one is chosen.
    val ends = remember { cur.expiresAtMs.takeIf { it > Snowflake.nowMs() } }
    var clearAfter by remember { mutableIntStateOf(if (ends != null) Times.KEPT else 0) }
    CtrlBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!keyboardOnItsSide()) Text(stringResource(R.string.custom_status), style = MaterialTheme.typography.titleLarge)
            Row(verticalAlignment = Alignment.CenterVertically) {
                CtrlTextField(emoji, { emoji = it.take(8) }, Modifier.width(76.dp), placeholder = { Text("🙂") }, singleLine = true)
                Spacer(Modifier.width(8.dp))
                CtrlTextField(text, { text = it.take(128) }, Modifier.weight(1f), placeholder = { Text(stringResource(R.string.whats_up)) }, singleLine = true)
            }
            Chips(
                listOfNotNull(ends?.let { Times.KEPT to Times.message(ctx, it, true) }, 0 to stringResource(R.string.dont_clear), 30 to stringResource(R.string.m30), 60 to stringResource(R.string.h1), 240 to stringResource(R.string.h4), Times.TODAY to stringResource(R.string.today)),
                clearAfter, Modifier.padding(horizontal = 0.dp),
            ) { clearAfter = it }
            PillButton(stringResource(R.string.save), {
                val expires = Times.statusEnd(clearAfter, Snowflake.nowMs(), ends ?: 0)
                val cs = UserSettings.CustomStatus(text = text, emojiId = if (emoji == cur.emojiName) cur.emojiId else 0, emojiName = emoji, expiresAtMs = expires)
                s.setCustomStatus(if (cs.text.isEmpty() && cs.emojiName.isEmpty()) null else cs) { ctx.toast(ctx.humanize(it)) }
                onDismiss()
            }, Modifier.fillMaxWidth())
            Text(
                stringResource(R.string.clear_status), style = MaterialTheme.typography.labelLarge, color = CtrlColors.Muted,
                modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(12.dp)).clickable {
                    s.setCustomStatus(null) { ctx.toast(ctx.humanize(it)) }
                    onDismiss()
                }.padding(12.dp),
            )
        }
    }
}
