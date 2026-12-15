package com.vknxworks.fluxctrl.ui.settings

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.widget.Toast
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.automirrored.outlined.ViewList
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Gif
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material.icons.outlined.Password
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.lock.LockVault
import com.vknxworks.fluxctrl.data.settings.AppSettings
import com.vknxworks.fluxctrl.data.settings.LoadMedia
import com.vknxworks.fluxctrl.data.settings.LockTimeout
import com.vknxworks.fluxctrl.ui.components.Group
import com.vknxworks.fluxctrl.ui.components.GroupChoice
import com.vknxworks.fluxctrl.ui.components.GroupRow
import com.vknxworks.fluxctrl.ui.components.GroupSwitch
import com.vknxworks.fluxctrl.ui.components.ScreenTopBar
import com.vknxworks.fluxctrl.ui.lock.AppLock
import com.vknxworks.fluxctrl.ui.lock.PinRequest
import com.vknxworks.fluxctrl.ui.lock.findActivity
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.NotifyGuildRoute
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.theme.PulseAccent
import kotlinx.coroutines.launch

/**
 * Settings, opened from the You page: appearance, notifications, calls and background mode, chat (Enter key, typing,
 * link previews, pictures on mobile data, GIFs, spoilers, clock, compact messages), privacy and security (the app
 * lock), and the settings backup (as FluxCtrl for Linux's). FluxCtrl follows the phone's dark theme (Ctrl Tonal), so there is no theme setting.
 */
@Composable
fun SettingsScreen() {
    val context = LocalContext.current
    val c = context.container
    val nav = LocalNavigator.current
    val s = session()
    val settings by c.settings.settings.collectAsStateWithLifecycle()
    fun set(background: Boolean = false, transform: (AppSettings) -> AppSettings) {
        c.appScope.launch {
            c.settings.update(transform)
            if (background) c.applyBackground()
        }
    }
    Column(Modifier.fillMaxSize()) {
        ScreenTopBar(stringResource(R.string.settings))
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).navigationBarsPadding().padding(top = 4.dp, bottom = 24.dp)) {
            Group(stringResource(R.string.pulse_appearance)) {
                GroupSwitch(stringResource(R.string.pulse_wallpaper), stringResource(R.string.pulse_wallpaper_subtitle), checked = PulseAccent.enabled, onChange = { PulseAccent.set(it) })
                GroupSwitch(stringResource(R.string.island_reduce_transparency), stringResource(R.string.island_reduce_transparency_subtitle), checked = PulseAccent.reduceTransparency, onChange = { PulseAccent.changeReduceTransparency(it) })
                GroupSwitch(stringResource(R.string.compact_messages), stringResource(R.string.compact_messages_sub), checked = settings.compact, icon = Icons.AutoMirrored.Outlined.ViewList) { on -> set { it.copy(compact = on) } }
            }

            Group(stringResource(R.string.notifications), footer = stringResource(R.string.notifications_footer)) {
                // On only when Android lets FluxCtrl notify too; turning it on asks for that (or, refused for good,
                // opens FluxCtrl's notification settings in Android).
                val activity = LocalActivity.current
                var allowed by remember { mutableStateOf(c.notifier.allowed()) }
                LifecycleResumeEffect(Unit) {
                    allowed = c.notifier.allowed()
                    onPauseOrDispose { }
                }
                val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
                    allowed = ok
                    if (ok) set(true) { it.copy(notifications = true) }
                    else if (activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false) {
                        AppLock.expectReturn()
                        runCatching { context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)) }
                    }
                }
                GroupSwitch(stringResource(R.string.notifications), checked = settings.notifications && allowed, icon = Icons.Outlined.NotificationsNone) { on ->
                    if (on && !allowed) {
                        AppLock.expectReturn()
                        ask.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else set(true) { it.copy(notifications = on) }
                }
                GroupSwitch(stringResource(R.string.show_message_text), stringResource(R.string.show_message_text_sub), checked = settings.notificationText, icon = Icons.Outlined.Visibility) { on -> set { it.copy(notificationText = on) } }
                GroupSwitch(stringResource(R.string.ring_for_calls), stringResource(R.string.ring_for_calls_sub), checked = settings.ring, icon = Icons.Outlined.Call) { on -> set { it.copy(ring = on) } }
                GroupSwitch(stringResource(R.string.run_in_background), stringResource(R.string.run_in_background_sub), checked = settings.background, icon = Icons.Outlined.Sync) { on -> set(true) { it.copy(background = on) } }
                if (settings.background) {
                    GroupChoice(
                        stringResource(R.string.with_app_closed),
                        listOf(false to stringResource(R.string.stay_connected), true to stringResource(R.string.push_unifiedpush)),
                        settings.push, icon = Icons.Outlined.NotificationsActive,
                    ) { on -> set(true) { it.copy(push = on) } }
                    if (settings.push) {
                        val st by c.push.status.collectAsStateWithLifecycle()
                        val dists = remember(st) { c.push.distributors() }
                        GroupRow(
                            stringResource(R.string.push_status),
                            when (val v = st) {
                                is com.vknxworks.fluxctrl.data.Push.Status.Active -> stringResource(R.string.push_registered)
                                is com.vknxworks.fluxctrl.data.Push.Status.Registering -> stringResource(R.string.push_registering)
                                is com.vknxworks.fluxctrl.data.Push.Status.NoDistributor -> stringResource(R.string.push_no_distributor)
                                is com.vknxworks.fluxctrl.data.Push.Status.Failed -> stringResource(R.string.push_failed, v.why)
                                else -> stringResource(R.string.push_off)
                            },
                            Icons.Outlined.CloudSync,
                        )
                        if (dists.size > 1) GroupChoice(stringResource(R.string.push_distributor), dists.map { it to (runCatching { context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(it, 0)).toString() }.getOrDefault(it)) }, settings.pushDistributor.ifEmpty { dists.first() }, icon = Icons.Outlined.Apps) { d ->
                            set(true) { it.copy(pushDistributor = d) }
                        }
                    }
                }
                if (s != null) GroupRow(stringResource(R.string.dm_notifications), icon = Icons.AutoMirrored.Outlined.Chat, showChevron = true, onClick = { nav.navigate(NotifyGuildRoute(0)) })
            }

            Group(stringResource(R.string.chat)) {
                GroupSwitch(stringResource(R.string.enter_sends), stringResource(R.string.enter_sends_sub), checked = settings.enterSends, icon = Icons.Outlined.Keyboard) { on -> set { it.copy(enterSends = on) } }
                GroupSwitch(stringResource(R.string.show_typing), checked = settings.sendTyping, icon = Icons.Outlined.EditNote) { on -> set { it.copy(sendTyping = on) } }
                GroupSwitch(stringResource(R.string.link_previews), stringResource(R.string.link_previews_sub), checked = settings.embeds, icon = Icons.Outlined.Link) { on -> set { it.copy(embeds = on) } }
                GroupChoice(stringResource(R.string.load_pictures), LoadMedia.entries.map { it to stringResource(it.label) }, settings.loadMedia, icon = Icons.Outlined.Image) { v -> set { it.copy(loadMedia = v) } }
                GroupSwitch(stringResource(R.string.autoplay_gifs), checked = settings.autoplayGifs, icon = Icons.Outlined.Gif) { on -> set { it.copy(autoplayGifs = on) } }
                GroupSwitch(stringResource(R.string.show_spoilers), stringResource(R.string.show_spoilers_sub), checked = settings.revealSpoilers, icon = Icons.Outlined.Visibility) { on -> set { it.copy(revealSpoilers = on) } }
                GroupSwitch(stringResource(R.string.clock_24h), checked = settings.clock24h, icon = Icons.Outlined.Schedule) { on -> set { it.copy(clock24h = on) } }
            }

            Group(stringResource(R.string.calls), footer = stringResource(R.string.calls_footer)) {
                GroupRow(stringResource(R.string.mic_camera), stringResource(R.string.mic_camera_sub), Icons.Outlined.Mic)
            }

            PrivacyAndSecurityGroup(settings)

            BackupGroup()
        }
    }
}

/** Privacy and security: the shared Ctrl series app lock, then hiding FluxCtrl in screenshots and recent apps. */
@Composable
private fun PrivacyAndSecurityGroup(settings: AppSettings) {
    val context = LocalContext.current
    val c = context.container
    val bioAvailable = remember { AppLock.biometricAvailable(context) }
    val lockOn = c.vault.enabled
    Group(stringResource(R.string.group_privacy)) {
        GroupSwitch(stringResource(R.string.app_lock), stringResource(R.string.app_lock_subtitle), checked = lockOn, icon = Icons.Outlined.Lock) { on ->
            AppLock.request = if (on) PinRequest.ENABLE else PinRequest.DISABLE
        }
        if (lockOn) {
            GroupRow(stringResource(R.string.lock_change_pin), stringResource(R.string.lock_change_pin_subtitle, LockVault.PIN_MIN), icon = Icons.Outlined.Password, showChevron = true, onClick = { AppLock.request = PinRequest.CHANGE })
            GroupSwitch(
                stringResource(R.string.lock_fingerprint),
                stringResource(if (bioAvailable || c.vault.biometricEnabled) R.string.lock_fingerprint_subtitle else R.string.lock_fingerprint_unavailable),
                checked = c.vault.biometricEnabled,
                icon = Icons.Outlined.Fingerprint,
            ) { on ->
                if (!on) {
                    c.vault.disableBiometric()
                } else if (bioAvailable) {
                    val activity = context.findActivity()
                    val cipher = c.vault.biometricEnrolCipher()
                    if (activity == null || cipher == null) {
                        Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                    } else {
                        AppLock.biometricPrompt(activity, context.getString(R.string.lock_fingerprint_enable_title), context.getString(R.string.lock_fingerprint_enable_subtitle), cipher) { unlocked ->
                            if (!c.vault.finishBiometricEnrol(unlocked)) Toast.makeText(context, context.getString(R.string.lock_fingerprint_setup_failed), Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            GroupChoice(stringResource(R.string.lock_again), LockTimeout.entries.map { it to stringResource(it.label) }, settings.lockTimeout, icon = Icons.Outlined.Timer) { t ->
                c.appScope.launch { c.settings.update { it.copy(lockTimeout = t) } }
            }
        }
        GroupSwitch(stringResource(R.string.hide_screenshots), stringResource(R.string.hide_screenshots_subtitle), checked = settings.hideScreenshots, icon = Icons.Outlined.VisibilityOff) { on ->
            c.appScope.launch { c.settings.update { it.copy(hideScreenshots = on) } }
        }
        GroupSwitch(stringResource(R.string.hide_recents), stringResource(R.string.hide_recents_subtitle), checked = settings.hideRecents, icon = Icons.Outlined.Layers) { on ->
            c.appScope.launch { c.settings.update { it.copy(hideRecents = on) } }
        }
    }
}
