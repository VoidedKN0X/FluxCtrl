package com.vknxworks.fluxctrl.ui.nav

import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.offset
import com.vknxworks.fluxctrl.ui.*
import com.vknxworks.fluxctrl.ui.components.*
import com.vknxworks.fluxctrl.ui.nav.*
import com.vknxworks.fluxctrl.ui.screens.*
import com.vknxworks.fluxctrl.ui.chat.*

import com.vknxworks.fluxctrl.data.flux.*
import androidx.compose.material.icons.outlined.*

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.outlined.Chat
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Inbox
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.container
import com.vknxworks.fluxctrl.ui.chat.ChatScreen
import com.vknxworks.fluxctrl.ui.components.CtrlBottomBar
import com.vknxworks.fluxctrl.ui.components.LocalBottomClearance
import com.vknxworks.fluxctrl.ui.components.TabItem
import com.vknxworks.fluxctrl.ui.home.DmsTab
import com.vknxworks.fluxctrl.ui.home.MentionsTab
import com.vknxworks.fluxctrl.ui.home.ServersTab
import com.vknxworks.fluxctrl.ui.screens.ForumScreen
import com.vknxworks.fluxctrl.ui.screens.FriendsScreen
import com.vknxworks.fluxctrl.ui.screens.GuildScreen
import com.vknxworks.fluxctrl.ui.screens.MembersScreen
import com.vknxworks.fluxctrl.ui.screens.NotifyChannelScreen
import com.vknxworks.fluxctrl.ui.screens.NotifyGuildScreen
import com.vknxworks.fluxctrl.ui.screens.PinsScreen
import com.vknxworks.fluxctrl.ui.screens.ProfileScreen
import com.vknxworks.fluxctrl.ui.screens.SearchScreen
import com.vknxworks.fluxctrl.ui.screens.ViewerScreen
import com.vknxworks.fluxctrl.ui.session
import com.vknxworks.fluxctrl.ui.settings.SettingsScreen
import com.vknxworks.fluxctrl.ui.settings.YouScreen
import com.vknxworks.fluxctrl.ui.signin.IpAuthScreen
import com.vknxworks.fluxctrl.ui.signin.MfaScreen
import com.vknxworks.fluxctrl.ui.signin.RegisterScreen
import com.vknxworks.fluxctrl.ui.signin.SignInScreen
import com.vknxworks.fluxctrl.ui.signin.WelcomeScreen
import com.vknxworks.fluxctrl.ui.theme.CtrlColors
import com.vknxworks.fluxctrl.ui.theme.LocalCtrlColors
import com.vknxworks.fluxctrl.ui.theme.PulseStatusBar
import com.vknxworks.fluxctrl.ui.theme.islandSource
import com.vknxworks.fluxctrl.ui.theme.pulseBackground
import com.vknxworks.fluxctrl.ui.theme.pulseGlow
import com.vknxworks.fluxctrl.ui.tick
import kotlinx.coroutines.launch

@Composable
fun AppRoot() {
    Surface(Modifier.fillMaxSize().pulseBackground(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground) {
        MainScaffold()
    }
}

private data class TopDest(val key: String, val route: Any, @StringRes val label: Int, val icon: ImageVector, val selectedIcon: ImageVector)

/** Only content tabs: Settings and About open from the profile picture. */
private val topDestinations = listOf(
    TopDest("chats", DmsRoute, R.string.tab_chats, Icons.AutoMirrored.Outlined.Chat, Icons.AutoMirrored.Filled.Chat),
    TopDest("communities", ServersRoute, R.string.tab_communities, Icons.Outlined.Groups, Icons.Filled.Groups),
    TopDest("inbox", MentionsRoute, R.string.tab_inbox, Icons.Outlined.Inbox, Icons.Filled.Inbox),
)

/** Targets other apps, notifications and shortcuts asked to open, waiting for the screen to show them. */
object OpenRequests {
    val pending = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)

    /** An invite (code) to show on the Communities tab. */
    val invite = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
}

@Composable
private fun MainScaffold() {
    val c = LocalContext.current.container
    val navController = rememberNavController()
    val s = session()
    val signedIn = s != null
    val settings by c.settings.settings.collectAsState()
    val loaded by c.settings.loaded.collectAsState()
    val backStack by navController.currentBackStackEntryAsState()
    val dest = backStack?.destination
    val selectedIndex = topDestinations.indexOfFirst { top -> dest?.hierarchy?.any { it.hasRoute(top.route::class) } == true }

    fun selectTab(i: Int) {
        // The tab you're already on: back to the top of its page.
        if (i == selectedIndex) {
            TabReselect.fire(topDestinations[i].route)
            return
        }
        navController.navigate(topDestinations[i].route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
        val key = topDestinations[i].key
        c.appScope.launch { c.settings.remember { it.copy(lastTab = key) } }
    }

    val navigator = remember(navController) { Navigator(navController) { key -> topDestinations.indexOfFirst { it.key == key }.takeIf { it >= 0 }?.let { selectTab(it) } } }

    // Signing in or out starts over at the tabs or the welcome screen; at the start, the tab shown last opens.
    var shownSignedIn by rememberSaveable { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(signedIn, loaded) {
        if (!loaded) return@LaunchedEffect
        val before = shownSignedIn
        shownSignedIn = signedIn
        if (before == null) {
            val last = topDestinations.indexOfFirst { it.key == settings.lastTab }
            val atStart = navController.currentBackStackEntry?.destination?.hasRoute(DmsRoute::class) == true
            if (signedIn && last > 0 && atStart) selectTab(last)
            return@LaunchedEffect
        }
        if (before == signedIn) return@LaunchedEffect
        navController.navigate(if (signedIn) DmsRoute else WelcomeRoute) { popUpTo(navController.graph.id) { inclusive = true } }
    }
    // Things other apps, notifications and shortcuts asked to open.
    val opening by OpenRequests.pending.collectAsState()
    LaunchedEffect(opening, signedIn, shownSignedIn) {
        val t = opening ?: return@LaunchedEffect
        if (!signedIn || shownSignedIn != true) return@LaunchedEffect
        OpenRequests.pending.value = null
        navigator.open(t)
    }

    val badges: List<Int> = if (s != null) {
        s.tick()
        val st = s.store
        listOf(st.privateUnread(), st.guilds.keys.sumOf { st.guildUnread(it).second }, 0)
    } else listOf(0, 0, 0)
    val items = topDestinations.mapIndexed { i, d -> TabItem(stringResource(d.label), d.icon, d.selectedIcon, badges[i]) }

    // One navigation host for both layouts: turning the phone keeps the page you were on and what you typed.
    val shown = rememberUpdatedState(signedIn)
    val host = remember(navController) { movableContentOf { AppNavHost(navController, shown.value) } }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        BoxWithConstraints(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).pulseGlow(LocalCtrlColors.current.isDark)) {
            if (maxWidth >= 600.dp) {
                // Tablets and unfolded foldables: a side rail.
                // Sideways, the navigation buttons and the camera cutout sit at the left or right edge: keep clear of them.
                Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal))) {
                    if (selectedIndex >= 0) NavigationRail(
                        containerColor = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.fillMaxHeight().statusBarsPadding(),
                    ) {
                        Spacer(Modifier.weight(1f))
                        items.forEachIndexed { i, top ->
                            val selected = i == selectedIndex
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectTab(i) },
                                icon = {
                                    Box {
                                        Icon(if (selected) top.selectedIcon else top.icon, contentDescription = top.label)
                                        // Beside the icon, not on it.
                                        if (top.badge > 0) com.vknxworks.fluxctrl.ui.components.TabCount(top.badge, Modifier.align(Alignment.TopStart).offset(21.dp, (-5).dp).wrapContentWidth(Alignment.Start, unbounded = true))
                                    }
                                },
                                label = { Text(top.label, Modifier.padding(horizontal = 8.dp), maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = CtrlColors.OnAccent,
                                    selectedTextColor = CtrlColors.Text,
                                    indicatorColor = CtrlColors.Accent,
                                    unselectedIconColor = CtrlColors.Muted,
                                    unselectedTextColor = CtrlColors.Muted,
                                ),
                            )
                        }
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.weight(1f).fillMaxHeight().navigationBarsPadding()) { host() }
                }
            } else {
                PhoneLayout(host, selectedIndex >= 0, selectedIndex, items, ::selectTab)
            }
            PulseStatusBar(LocalCtrlColors.current.isDark)
        }
    }
}

/**
 * Phones: content runs edge to edge and scrolls under the floating bottom bar (20dp from the sides, 28dp above the
 * navigation bar). The bar shows on the main tabs; pushed screens get the full height.
 */
@Composable
private fun PhoneLayout(host: @Composable () -> Unit, showTabs: Boolean, selectedIndex: Int, items: List<TabItem>, onSelect: (Int) -> Unit) {
    val density = LocalDensity.current
    var overlayHeight by remember { mutableStateOf(0.dp) }
    CompositionLocalProvider(LocalBottomClearance provides if (showTabs) overlayHeight else 0.dp) {
        Box(Modifier.fillMaxSize()) {
            // The page comes from the layout with the rail, which had kept it clear of the navigation bar. Without a word about that here it
            // went on leaving that height out, and the keyboard covered as much of the field above it.
            Box(Modifier.fillMaxSize().consumeWindowInsets(WindowInsets(0, 0, 0, 0))) { host() }
            AnimatedVisibility(
                visible = showTabs,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { overlayHeight = with(density) { it.height.toDp() } },
            ) {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 12.dp)) {
                    CtrlBottomBar(items = items, selectedIndex = selectedIndex, onSelect = onSelect)
                }
            }
        }
    }
}

@Composable
private fun AppNavHost(navController: NavHostController, signedIn: Boolean) {
    // Fixed once: signing in or out navigates instead of changing the graph.
    val start = remember { if (signedIn) DmsRoute else WelcomeRoute }
    NavHost(navController, startDestination = start, modifier = Modifier.islandSource()) {
        composable<WelcomeRoute> { WelcomeScreen() }
        composable<SignInRoute> { SignInScreen() }
        composable<MfaRoute> { MfaScreen() }
        composable<IpAuthRoute> { IpAuthScreen() }
        composable<RegisterRoute> { RegisterScreen() }
        composable<ServersRoute> { ServersTab() }
        composable<DmsRoute> { DmsTab() }
        composable<MentionsRoute> { MentionsTab() }
        composable<YouRoute> { YouScreen() }
        composable<SettingsRoute> { SettingsScreen() }
        composable<FriendsRoute> { FriendsScreen() }
        composable<GuildRoute> { GuildScreen(it.toRoute<GuildRoute>().guild) }
        composable<ChatRoute> { val r = it.toRoute<ChatRoute>(); ChatScreen(r.channel, r.around) }
        composable<ForumRoute> { val r = it.toRoute<ForumRoute>(); ForumScreen(r.channel, r.threads) }
        composable<MembersRoute> { MembersScreen(it.toRoute<MembersRoute>().channel) }
        composable<PinsRoute> { PinsScreen(it.toRoute<PinsRoute>().channel) }
        composable<SearchRoute> { SearchScreen(it.toRoute<SearchRoute>().channel) }
        composable<ProfileRoute> { val r = it.toRoute<ProfileRoute>(); ProfileScreen(r.user, r.guild.takeIf { g -> g != 0L }) }
        composable<NotifyGuildRoute> { NotifyGuildScreen(it.toRoute<NotifyGuildRoute>().guild.takeIf { g -> g != 0L }) }
        composable<NotifyChannelRoute> { NotifyChannelScreen(it.toRoute<NotifyChannelRoute>().channel) }
        composable<ViewerRoute> { ViewerScreen(it.toRoute()) }
    }
}
