package com.vknxworks.fluxctrl.ui.components

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container
import kotlinx.coroutines.launch

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.Gutter
import com.vknxworks.fluxctrl.ui.theme.glass

/** A row of a list drawn as one card (first and last rows round the card's corners). */
fun Modifier.cardItem(index: Int, count: Int): Modifier {
    val top = if (index == 0) 28.dp else 0.dp
    val bottom = if (index == count - 1) 28.dp else 0.dp
    return padding(horizontal = Gutter).glass(RoundedCornerShape(top, top, bottom, bottom))
}

/**
 * A list row in the series' style (like GroupRow): something on the left (a picture), the title (bold when there's
 * something unread, dimmed when muted), a subtitle, and something on the right. Tap and long-press.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    bold: Boolean = false,
    dimmed: Boolean = false,
    divider: Boolean = false,
    titleColor: Color = CtrlColors.Text,
    onLongClick: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .fillMaxWidth()
            .then(if (divider) Modifier.topDivider(CtrlColors.Outline) else Modifier)
            .heightIn(min = 58.dp)
            .then(
                if (onClick != null || onLongClick != null) Modifier.combinedClickable(
                    onClick = { onClick?.invoke() },
                    onLongClick = onLongClick?.let { f -> { haptics.performHapticFeedback(HapticFeedbackType.LongPress); f() } },
                ) else Modifier,
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium),
                color = if (dimmed) CtrlColors.Muted else titleColor,
                maxLines = textLines(2), overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = CtrlColors.Muted, maxLines = textLines(2), overflow = TextOverflow.Ellipsis)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
    }
}

/** A menu as a bottom sheet with a title and rows (the series has no dropdown menus). */
@Composable
fun MenuSheet(title: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    CtrlBottomSheet(onDismissRequest = onDismiss) {
        Text(title, style = MaterialTheme.typography.titleLarge, maxLines = textLines(2), overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp))
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 16.dp)) {
            Group { content() }
        }
    }
}

@Composable
fun SheetAction(title: String, icon: ImageVector, color: Color = CtrlColors.Text, subtitle: String? = null, onClick: () -> Unit) {
    GroupRow(title, subtitle = subtitle, icon = icon, iconTint = color, titleColor = color, onClick = onClick)
}

@Composable
fun LoadingView(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(Modifier.size(32.dp), color = CtrlColors.Accent, strokeWidth = 3.dp)
    }
}

@Composable
fun ErrorView(text: String, modifier: Modifier = Modifier, onRetry: (() -> Unit)? = null) {
    MessageView(Icons.Outlined.ErrorOutline, stringResource(R.string.couldnt_load), text, modifier, if (onRetry != null) stringResource(R.string.try_again) else null, onRetry)
}

/** Space at the bottom of a list so nothing hides behind the floating bar. */
@Composable
fun listPadding(top: Int = 4) = PaddingValues(top = top.dp, bottom = 24.dp + LocalBottomClearance.current)

@Composable
fun ColumnGap() = Spacer(Modifier.size(8.dp))
