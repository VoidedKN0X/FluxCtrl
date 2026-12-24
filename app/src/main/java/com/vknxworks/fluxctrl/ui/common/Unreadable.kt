package com.vknxworks.fluxctrl.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.ui.components.ConfirmDialog
import com.vknxworks.fluxctrl.ui.components.CtrlButton
import com.vknxworks.fluxctrl.ui.components.WarningCard
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import kotlinx.coroutines.launch

/** Instead of the sign-in buttons: you were signed in, and the saved sign-in can't be opened. */
@Composable
fun AccountUnreadable() {
    val c = LocalContext.current.container
    val mayStart by c.account.mayStartNew.collectAsStateWithLifecycle()
    var asking by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(horizontal = Gutter), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WarningCard(stringResource(R.string.account_unreadable), Icons.Outlined.Lock)
        CtrlButton(stringResource(R.string.unreadable_try), { c.account.retry() }, Modifier.fillMaxWidth())
        if (mayStart) {
            TextButton(onClick = { asking = true }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.account_new), color = CtrlColors.Muted) }
        }
    }
    if (asking) {
        ConfirmDialog(
            title = stringResource(R.string.account_new_title),
            body = stringResource(R.string.account_new_body),
            confirm = stringResource(R.string.account_new),
            onDismiss = { asking = false },
            onConfirm = {
                asking = false
                c.appScope.launch { if (!c.account.startNew()) c.toast(c.context.getString(R.string.start_empty_failed)) }
            },
        )
    }
}
