package com.vknxworks.fluxctrl.ui.nav

import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*
import com.vknxworks.fluxctrl.container
import kotlinx.coroutines.launch

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavHostController

/** One place that knows where things open. */
class Navigator(val nav: NavHostController, private val selectTab: (String) -> Unit) {

    fun navigate(route: Any) = nav.navigate(route) { launchSingleTop = true }

    /**
     * Back from a pushed screen. Ignored while a navigation is still running (a second tap, or Space on a still-focused
     * back button, arrives while the previous screen animates out) and on the root screen: popping the root left an
     * empty NavHost (a blank tab under the bar).
     */
    fun back() {
        if (shouldPop(nav.previousBackStackEntry != null, nav.currentBackStackEntry?.lifecycle?.currentState == Lifecycle.State.RESUMED)) nav.popBackStack()
    }

    companion object {
        /** Whether Back may pop: there is a screen under this one, and this one has finished arriving. */
        fun shouldPop(hasPrevious: Boolean, currentResumed: Boolean): Boolean = hasPrevious && currentResumed
    }

    /**
     * Opens what a notification or launcher shortcut points at: a tab ("chats", "communities", "inbox"),
     * "guild/<id>", "channel/<id>[/<message>]", "profile/<user>[/<guild>]", "invite/<code>".
     */
    fun open(target: String) {
        val parts = target.split('/')
        val a1 = parts.getOrNull(1)?.toLongOrNull()
        val a2 = parts.getOrNull(2)?.toLongOrNull()
        when (parts[0]) {
            "chats", "communities", "inbox" -> {
                nav.popBackStack(nav.graph.findStartDestination().id, false)
                selectTab(parts[0])
            }
            "invite" -> parts.getOrNull(1)?.let { code ->
                nav.popBackStack(nav.graph.findStartDestination().id, false)
                selectTab("communities")
                OpenRequests.invite.value = code
            }
            "guild" -> a1?.let { navigate(GuildRoute(it)) }
            "channel" -> a1?.let { navigate(ChatRoute(it, a2 ?: 0)) }
            "profile" -> a1?.let { navigate(ProfileRoute(it, a2 ?: 0)) }
        }
    }
}

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("No navigator") }
