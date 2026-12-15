package com.vknxworks.fluxctrl.ui.screens

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container
import kotlinx.coroutines.launch

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.flux.previewUrl
import com.vknxworks.fluxctrl.ui.RemoteImage
import com.vknxworks.fluxctrl.ui.chat.rememberSaveFile
import com.vknxworks.fluxctrl.ui.components.CtrlSquareButton
import com.vknxworks.fluxctrl.ui.linkTarget
import com.vknxworks.fluxctrl.ui.nav.LocalNavigator
import com.vknxworks.fluxctrl.ui.nav.ViewerRoute
import com.vknxworks.fluxctrl.ui.openUrl
import com.vknxworks.fluxctrl.ui.session

private data class Media(val url: String, val show: String, val video: Boolean, val gif: Boolean, val name: String)

private fun nameOf(url: String) = url.substringAfterLast('/').substringBefore('?').ifEmpty { "image" }

/**
 * Pictures and videos full screen: swipe between a message's media, pinch or double-tap to zoom, videos and GIFs
 * play, save to a file of your choice or open in the browser.
 */
@Composable
fun ViewerScreen(r: ViewerRoute) {
    val s = session()
    val nav = LocalNavigator.current
    val ctx = LocalContext.current
    val save = rememberSaveFile(s)
    val (items, start) = remember(r) {
        val m = s?.store?.message(r.channel, r.message)
        when {
            r.url.isNotEmpty() -> listOf(Media(r.url, r.url, false, false, nameOf(r.url))) to 0
            m != null && r.embed >= 0 -> {
                val e = m.embeds.getOrNull(r.embed)
                val kind = e?.kind ?: "rich"
                val media = when {
                    e == null -> null
                    kind == "gifv" -> e.video?.let { v -> Media(v.url, v.proxyUrl ?: v.url, true, true, "animation.mp4") }
                    kind == "video" -> null
                    else -> (e.image ?: e.thumbnail)?.let { i -> Media(i.url, i.proxyUrl ?: i.url, false, false, nameOf(i.url)) }
                }
                if (media == null) {
                    // Videos on other sites open there.
                    e?.url?.let { u -> linkTarget(u)?.let { nav.open(it) } ?: openUrl(ctx, u) }
                    emptyList<Media>() to 0
                } else listOf(media) to 0
            }
            m != null -> {
                val out = mutableListOf<Media>()
                var startAt = 0
                m.attachments.forEachIndexed { i, a ->
                    if (a.isImage() || a.isVideo()) {
                        if (i == r.index) startAt = out.size
                        out += Media(a.url, if (a.isVideo()) a.proxyUrl else previewUrl(a.proxyUrl, minOf(a.width ?: 1600, 1600), minOf(a.height ?: 1600, 1600)), a.isVideo(), false, a.filename)
                    }
                }
                out to startAt
            }
            else -> emptyList<Media>() to 0
        }
    }
    if (items.isEmpty()) {
        androidx.compose.runtime.LaunchedEffect(Unit) { nav.back() }
        return
    }
    val pager = rememberPagerState(initialPage = start) { items.size }
    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(pager, Modifier.fillMaxSize()) { page ->
            val m = items[page]
            if (m.video) VideoPage(m) else ZoomPicture(m.show)
        }
        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            CtrlSquareButton(Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.back), onClick = nav::back)
            Spacer(Modifier.width(12.dp))
            if (items.size > 1) Text(stringResource(R.string.n_of, pager.currentPage + 1, items.size), color = Color.White, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            else Spacer(Modifier.weight(1f))
            CtrlSquareButton(Icons.Outlined.OpenInBrowser, stringResource(R.string.open_in_browser), onClick = { openUrl(ctx, items[pager.currentPage].url) })
            Spacer(Modifier.width(8.dp))
            CtrlSquareButton(Icons.Outlined.Download, stringResource(R.string.save), onClick = { val m = items[pager.currentPage]; save(m.url, m.name) })
        }
    }
}

@Composable
private fun ZoomPicture(url: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 5f)
        offset = if (scale > 1f) offset + pan else Offset.Zero
    }
    Box(
        Modifier.fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f }) }
            .transformable(state, canPan = { scale > 1f }),
        contentAlignment = Alignment.Center,
    ) {
        RemoteImage(
            url, Modifier.fillMaxSize().graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            contentScale = ContentScale.Fit, maxPx = 2048, placeholder = Color.Black,
        )
    }
}

@Composable
private fun VideoPage(m: Media) {
    Column(Modifier.fillMaxSize().navigationBarsPadding(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
        AndroidView(
            factory = { c ->
                VideoView(c).apply {
                    if (!m.gif) setMediaController(MediaController(c).also { it.setAnchorView(this) })
                    setOnPreparedListener { p -> p.isLooping = m.gif; start() }
                    setVideoURI(Uri.parse(m.show))
                }
            },
            onRelease = { it.stopPlayback() },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
