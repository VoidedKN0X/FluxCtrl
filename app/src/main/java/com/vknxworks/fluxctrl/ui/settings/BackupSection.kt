package com.vknxworks.fluxctrl.ui.settings

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.vknxworks.fluxctrl.BuildConfig
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.data.settings.BackupFormatException
import com.vknxworks.fluxctrl.data.settings.SettingsBackup
import com.vknxworks.fluxctrl.data.settings.SettingsBackups
import com.vknxworks.fluxctrl.ui.components.CtrlAlertDialog
import com.vknxworks.fluxctrl.ui.components.Group
import com.vknxworks.fluxctrl.ui.components.GroupRow
import com.vknxworks.fluxctrl.ui.lock.AppLock
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.PulseAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.OffsetDateTime

/**
 * Export and import of FluxCtrl's settings as a JSON file in a place you pick (the same format as FluxCtrl for
 * Linux). The file never holds your Fluxer sign-in, the app lock's PIN or keys; importing one says what it replaces
 * and asks first, and privacy settings only get stricter.
 */
@Composable
fun BackupGroup() {
    val context = LocalContext.current
    val c = context.container
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<SettingsBackup?>(null) }

    fun toast(id: Int) = Toast.makeText(context, id, Toast.LENGTH_LONG).show()

    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        val app = context.applicationContext
        // In the app's scope, so leaving Settings right after picking the file doesn't cut the file short.
        c.appScope.launch {
            // Read now: Android may have ended the app behind its file page. What only counts while yours can't be read isn't yours.
            val own = c.settings.ownOrNull()
            if (own == null) {
                withContext(Dispatchers.IO) { com.vknxworks.fluxctrl.data.ChosenFile.deleteIfEmpty(app.contentResolver, uri) }
                withContext(Dispatchers.Main) { Toast.makeText(app, R.string.settings_unreadable, Toast.LENGTH_LONG).show() }
                return@launch
            }
            val ok = runCatching {
                val text = SettingsBackups.export(SettingsBackups.from(own, PulseAccent.enabled, PulseAccent.reduceTransparency, c.account.instance()?.origin ?: own.lastServer, OffsetDateTime.now().toString()))
                withContext(Dispatchers.IO) {
                    com.vknxworks.fluxctrl.data.ChosenFile.write(app.contentResolver, uri) { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
            }.isSuccess
            // Nothing got as far as the file: a new one is still empty then.
            if (!ok) withContext(Dispatchers.IO) { com.vknxworks.fluxctrl.data.ChosenFile.deleteIfEmpty(app.contentResolver, uri) }
            withContext(Dispatchers.Main) {
                Toast.makeText(app, if (ok) R.string.backup_saved else R.string.backup_save_failed, Toast.LENGTH_LONG).show()
            }
        }
    }

    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = runCatching {
                val text = withContext(Dispatchers.IO) { readSmall(context, uri) } ?: throw BackupFormatException(newer = false)
                SettingsBackups.parse(text)
            }
            result.onSuccess { pending = it }.onFailure { e ->
                toast(if (e is BackupFormatException && e.newer) R.string.backup_too_new else R.string.backup_not_valid)
            }
        }
    }

    Group(stringResource(R.string.backup_title), footer = stringResource(R.string.backup_footer)) {
        GroupRow(
            stringResource(R.string.backup_save),
            stringResource(R.string.backup_save_sub),
            icon = Icons.Outlined.FileDownload,
            onClick = {
                // The file would say nothing of the settings that are there.
                if (c.settings.safe.unreadable.value) toast(R.string.settings_unreadable)
                else { AppLock.expectReturn(); save.launch("fluxctrl-settings-${LocalDate.now()}.json") }
            },
        )
        GroupRow(
            stringResource(R.string.backup_restore),
            stringResource(R.string.backup_restore_sub),
            icon = Icons.Outlined.FileUpload,
            onClick = { AppLock.expectReturn(); open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
        )
    }

    pending?.let { b ->
        CtrlAlertDialog(
            onDismissRequest = { pending = null },
            title = { Text(stringResource(R.string.backup_restore_title), style = MaterialTheme.typography.titleLarge) },
            text = { Text(stringResource(R.string.backup_restore_body, b.createdAt?.take(10) ?: "?"), style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    val app = context.applicationContext
                    // In the app's scope, so leaving Settings straight away doesn't stop the import halfway.
                    c.appScope.launch {
                        val saved = c.settings.update { SettingsBackups.apply(b, it, c.account.signedIn) }
                        c.applyBackground()
                        if (saved) withContext(Dispatchers.Main) {
                            b.wallpaperColour?.let { PulseAccent.set(it) }
                            b.reduceTransparency?.let { PulseAccent.changeReduceTransparency(it) }
                        }
                        // What couldn't be saved says so itself.
                        if (saved) withContext(Dispatchers.Main) { Toast.makeText(app, R.string.backup_restored, Toast.LENGTH_LONG).show() }
                    }
                }) { Text(stringResource(R.string.backup_restore_confirm)) }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text(stringResource(R.string.cancel), color = CtrlColors.Text) } },
        )
    }
}

private fun readSmall(context: Context, uri: Uri): String? =
    context.contentResolver.openInputStream(uri)?.use { input ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > SettingsBackups.MAX_BYTES) return@use null
        }
        out.toString(Charsets.UTF_8.name())
    }
