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

import kotlinx.serialization.Serializable

// Signed out: the server, then the sign-in steps
@Serializable data object WelcomeRoute
@Serializable data object SignInRoute
@Serializable data object MfaRoute
@Serializable data object IpAuthRoute
@Serializable data object RegisterRoute

// Tabs: Chats (direct messages and groups), Communities, Inbox (mentions and saved messages)
@Serializable data object ServersRoute
@Serializable data object DmsRoute
@Serializable data object MentionsRoute

// Opened from the profile picture: the You page, and Settings from there
@Serializable data object YouRoute
@Serializable data object SettingsRoute
@Serializable data object FriendsRoute

// Fluxer
@Serializable data class GuildRoute(val guild: Long)

/** A channel, DM or thread; [around]: a message to open at (0: the latest). */
@Serializable data class ChatRoute(val channel: Long, val around: Long = 0)

/** A forum channel's posts, or ([threads]) a text channel's threads (active and archived). */
@Serializable data class ForumRoute(val channel: Long, val threads: Boolean = false)
@Serializable data class MembersRoute(val channel: Long)
@Serializable data class PinsRoute(val channel: Long)
@Serializable data class SearchRoute(val channel: Long)
@Serializable data class ProfileRoute(val user: Long, val guild: Long = 0)

/** Notification settings of a server (0: your DM settings). */
@Serializable data class NotifyGuildRoute(val guild: Long = 0)
@Serializable data class NotifyChannelRoute(val channel: Long)

/** Pictures and videos full screen: a message's media from [index], an embed's ([embed] >= 0), or [url]. */
@Serializable data class ViewerRoute(val channel: Long = 0, val message: Long = 0, val index: Int = 0, val embed: Int = -1, val url: String = "")
