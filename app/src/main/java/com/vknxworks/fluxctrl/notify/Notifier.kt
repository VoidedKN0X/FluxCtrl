package com.vknxworks.fluxctrl.notify

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import com.vknxworks.fluxctrl.MainActivity
import com.vknxworks.fluxctrl.R
import com.vknxworks.fluxctrl.data.Session
import com.vknxworks.fluxctrl.data.flux.Markdown
import com.vknxworks.fluxctrl.data.flux.Message
import com.vknxworks.fluxctrl.data.flux.Notify
import com.vknxworks.fluxctrl.data.flux.arr
import com.vknxworks.fluxctrl.data.flux.avatarUrl
import com.vknxworks.fluxctrl.data.flux.get
import com.vknxworks.fluxctrl.data.flux.idOf
import com.vknxworks.fluxctrl.ui.lock.AppLock
import kotlinx.coroutines.launch

/**
 * Notifications in the Ctrl style: a message that your notification settings on the server say should notify (worked
 * out in Store, as FluxCtrl for Linux does) becomes a phone notification, one per channel with its latest lines, with
 * Mark as read and Reply (typed in the notification; not while the app lock is on); reading the channel here or on
 * another device takes it away. Incoming calls ring with the phone's ringtone, with Answer and Decline.
 */
class Notifier(private val ctx: Context, private val container: com.vknxworks.fluxctrl.AppContainer) {
    private val nm = ctx.getSystemService(NotificationManager::class.java)
    private val lines = HashMap<Long, MutableList<String>>()

    fun channels() {
        nm.createNotificationChannel(NotificationChannel(CH_MENTIONS, ctx.getString(R.string.ch_mentions), NotificationManager.IMPORTANCE_HIGH))
        nm.createNotificationChannel(NotificationChannel(CH_MESSAGES, ctx.getString(R.string.ch_messages), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_CALLS, ctx.getString(R.string.ch_calls), NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_RINGTONE), android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_NOTIFICATION_RINGTONE).setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_ONGOING, ctx.getString(R.string.ch_ongoing_call), NotificationManager.IMPORTANCE_LOW).apply { setShowBadge(false) })
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, ctx.getString(R.string.ch_service), NotificationManager.IMPORTANCE_MIN).apply { setShowBadge(false) })
    }

    fun allowed(): Boolean = ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(target: String, code: Int): PendingIntent = PendingIntent.getActivity(
        ctx, code,
        Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_OPEN).putExtra(MainActivity.EXTRA_TARGET, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(what: String, channel: Long, mutable: Boolean = false): PendingIntent = PendingIntent.getBroadcast(
        ctx, (what + channel).hashCode(),
        Intent(ctx, ActionReceiver::class.java).setAction(what).putExtra(ActionReceiver.EXTRA_CHANNEL, channel),
        PendingIntent.FLAG_UPDATE_CURRENT or if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE,
    )

    /** Shows (or updates) the notification for a message. */
    fun message(s: Session, m: Message, kind: Notify) {
        val prefs = container.settings.settings.value
        if (!prefs.notifications || kind == Notify.No || !allowed()) return
        val store = s.store
        val ch = store.channels[m.channelId]
        val guild = m.guildId ?: ch?.guildId
        val author = store.displayName(guild, m.author.id)
        val private = guild == null
        val group = ch?.kind == 3
        val title = when {
            guild != null -> "#${store.channelName(m.channelId)} · ${store.guilds[guild]?.name.orEmpty()}"
            group -> store.channelName(m.channelId)
            else -> author
        }
        val hide = !prefs.notificationText || (container.vault.enabled && !AppLock.unlocked)
        var text = Markdown.plain(Markdown.parse(m.content), store.names(guild))
        if (text.isBlank()) text = ctx.getString(
            when {
                m.attachments.isNotEmpty() -> R.string.sent_file
                m.stickerItems.isNotEmpty() -> R.string.sent_sticker
                m.embeds.isNotEmpty() -> R.string.sent_embed
                m.kind == 3 -> R.string.started_call
                else -> R.string.sent_message
            },
        )
        text = text.take(300)
        val line = if (private && !group) text else "$author: $text"
        val list = lines.getOrPut(m.channelId) { mutableListOf() }
        list += line
        while (list.size > 4) list.removeAt(0)
        val high = kind == Notify.Mention || private
        val b = Notification.Builder(ctx, if (high) CH_MENTIONS else CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setWhen(m.timeMs())
            .setShowWhen(true)
            .setContentIntent(open("channel/${m.channelId}/${m.id}", m.channelId.hashCode()))
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.mark_as_read), action(ActionReceiver.MARK_READ, m.channelId)).build())
        // On a locked phone only "New message" shows, not who wrote what (the phone's own setting can hide even that).
        b.setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(Notification.Builder(ctx, if (high) CH_MENTIONS else CH_MESSAGES).setSmallIcon(R.drawable.ic_notification).setContentTitle(ctx.getString(R.string.app_name)).setContentText(ctx.getString(R.string.new_message)).build())
        // Reply in the notification, never while the app lock is on (nobody answers as you without the PIN).
        if (!container.vault.enabled && s.store.canSend(m.channelId)) {
            val input = android.app.RemoteInput.Builder(ActionReceiver.KEY_REPLY).setLabel(ctx.getString(R.string.reply)).build()
            b.addAction(Notification.Action.Builder(null, ctx.getString(R.string.reply), action(ActionReceiver.REPLY, m.channelId, mutable = true)).addRemoteInput(input).setAllowGeneratedReplies(false).build())
        }
        if (hide) {
            b.setContentTitle(ctx.getString(R.string.app_name)).setContentText(ctx.getString(if (kind == Notify.Mention) R.string.new_mention else R.string.new_message))
        } else {
            b.setContentTitle(title).setContentText(list.last()).setStyle(Notification.InboxStyle().also { st -> list.forEach { st.addLine(it) } })
            avatarUrl(s.ep, m.author, 128)?.let { url ->
                val f = container.images.diskPath(url)
                if (f.exists()) BitmapFactory.decodeFile(f.path)?.let { b.setLargeIcon(it) } else s.scope.launch { container.images.load(url, 128) }
            }
        }
        runCatching { nm.notify(tag(m.channelId), 0, b.build()) }
    }

    /** The channel whose call rings now. */
    private var ringing: Long? = null

    /**
     * A call started or changed in a direct message or group: rings while it rings you (a minute at most), with
     * Answer and Decline; stops when it no longer does.
     */
    fun call(s: Session, channel: Long, ringsMe: Boolean, d: kotlinx.serialization.json.JsonElement) {
        val t = "call-$channel"
        val prefs = container.settings.settings.value
        if (!ringsMe || !prefs.notifications || !prefs.ring || !allowed() || container.calls.activeIn(channel)) {
            if (ringing == channel || !ringsMe) callEnded(channel)
            return
        }
        if (ringing == channel) return
        ringing = channel
        val store = s.store
        val caller = d["voice_states"].arr().firstNotNullOfOrNull { it.idOf("user_id") }?.takeIf { it != store.me.id }
        val name = caller?.let { store.displayName(null, it) } ?: store.channelName(channel)
        val hide = container.vault.enabled && !AppLock.unlocked
        val n = Notification.Builder(ctx, CH_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(Notification.CATEGORY_CALL)
            .setContentTitle(if (hide) ctx.getString(R.string.incoming_call) else ctx.getString(R.string.is_calling, name))
            .setContentText(ctx.getString(R.string.voice_call))
            .setOngoing(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(open("channel/$channel", channel.hashCode() + 1))
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.decline), action(ActionReceiver.DECLINE, channel)).build())
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.answer), open("call/$channel", channel.hashCode() + 2)).build())
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching { nm.notify(t, 0, n) }
    }

    /** The call stopped ringing (answered, declined, ended or picked up elsewhere). */
    fun callEnded(channel: Long) {
        if (ringing == channel) ringing = null
        runCatching { nm.cancel("call-$channel", 0) }
    }

    /** A message pushed through UnifiedPush (Fluxer chose to push it): one notification per channel, as from the Gateway. */
    fun pushed(channel: Long, title: String, body: String) {
        if (!allowed()) return
        val prefs = container.settings.settings.value
        val hide = !prefs.notificationText || (container.vault.enabled && !AppLock.unlocked)
        val list = lines.getOrPut(channel) { mutableListOf() }
        list += if (prefs.notificationText) body.take(300) else ctx.getString(R.string.new_message)
        while (list.size > 4) list.removeAt(0)
        val b = Notification.Builder(ctx, CH_MENTIONS)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setAutoCancel(true)
            .setShowWhen(true)
            .setContentIntent(open("channel/$channel", channel.hashCode()))
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.mark_as_read), action(ActionReceiver.MARK_READ, channel)).build())
        // On a locked phone only "New message" shows, not who wrote what (the phone's own setting can hide even that).
        b.setVisibility(Notification.VISIBILITY_PRIVATE).setPublicVersion(Notification.Builder(ctx, CH_MENTIONS).setSmallIcon(R.drawable.ic_notification).setContentTitle(ctx.getString(R.string.app_name)).setContentText(ctx.getString(R.string.new_message)).build())
        if (!container.vault.enabled) {
            val input = android.app.RemoteInput.Builder(ActionReceiver.KEY_REPLY).setLabel(ctx.getString(R.string.reply)).build()
            b.addAction(Notification.Action.Builder(null, ctx.getString(R.string.reply), action(ActionReceiver.REPLY, channel, mutable = true)).addRemoteInput(input).setAllowGeneratedReplies(false).build())
        }
        if (hide) b.setContentTitle(ctx.getString(R.string.app_name)).setContentText(ctx.getString(R.string.new_message))
        else b.setContentTitle(title).setContentText(list.last()).setStyle(Notification.InboxStyle().also { st -> list.forEach { st.addLine(it) } })
        runCatching { nm.notify(tag(channel), 0, b.build()) }
    }

    /** A call rings you through push (FluxCtrl isn't connected). */
    fun ringFromPush(channel: Long, caller: String?) {
        if (!allowed() || container.calls.activeIn(channel) || ringing == channel) return
        ringing = channel
        val hide = container.vault.enabled && !AppLock.unlocked
        val n = Notification.Builder(ctx, CH_CALLS)
            .setSmallIcon(R.drawable.ic_notification)
            .setCategory(Notification.CATEGORY_CALL)
            .setContentTitle(if (hide || caller == null) ctx.getString(R.string.incoming_call) else ctx.getString(R.string.is_calling, caller))
            .setContentText(ctx.getString(R.string.voice_call))
            .setOngoing(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(open("channel/$channel", channel.hashCode() + 1))
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.decline), action(ActionReceiver.DECLINE, channel)).build())
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.answer), open("call/$channel", channel.hashCode() + 2)).build())
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching { nm.notify("call-$channel", 0, n) }
    }

    /** The token stopped working while FluxCtrl wasn't on screen. */
    fun signedOut() {
        if (!allowed()) return
        val n = Notification.Builder(ctx, CH_MESSAGES)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.app_name))
            .setContentText(ctx.getString(R.string.signed_out_notification))
            .setAutoCancel(true)
            .setContentIntent(open("chats", 3))
            .build()
        runCatching { nm.notify("signed-out", 0, n) }
    }

    /** The ongoing call's notification (the call service's). */
    fun ongoingCall(title: String): Notification = Notification.Builder(ctx, CH_ONGOING)
        .setSmallIcon(R.drawable.ic_notification)
        .setCategory(Notification.CATEGORY_CALL)
        .setContentTitle(title)
        .setContentText(ctx.getString(R.string.call_ongoing))
        .setOngoing(true)
        .setContentIntent(PendingIntent.getActivity(ctx, 5, Intent(ctx, com.vknxworks.fluxctrl.call.CallActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        .build()

    private fun tag(channel: Long) = "channel-$channel"

    /** The channel was read (here or elsewhere): its notification goes. */
    fun withdraw(channel: Long) {
        lines.remove(channel)
        runCatching { nm.cancel(tag(channel), 0) }
    }

    /** Every notification FluxCtrl posted goes (sign out). */
    fun withdrawAll() {
        lines.clear()
        runCatching { nm.activeNotifications.filter { it.id == 0 && it.tag != null }.forEach { nm.cancel(it.tag, it.id) } }
    }

    fun serviceNotification(): Notification = Notification.Builder(ctx, CH_SERVICE)
        .setSmallIcon(R.drawable.ic_notification)
        .setContentTitle(ctx.getString(R.string.service_title))
        .setContentText(ctx.getString(R.string.service_text))
        .setOngoing(true)
        .setContentIntent(open("chats", 1))
        .build()

    companion object {
        const val CH_MENTIONS = "mentions"
        const val CH_MESSAGES = "messages"
        const val CH_CALLS = "calls"
        const val CH_SERVICE = "service"
        const val CH_ONGOING = "ongoing_call"
        const val SERVICE_ID = 4711
        const val CALL_ID = 4712
    }
}
