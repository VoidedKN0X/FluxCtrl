package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonObject

/** Fluxer's objects, as far as FluxCtrl uses them. Every field has a default (see [DJson]). */
object ChannelType {
    const val TEXT = 0
    const val DM = 1
    const val VOICE = 2
    const val GROUP_DM = 3
    const val CATEGORY = 4
    const val ANNOUNCEMENT = 5
    const val ANNOUNCEMENT_THREAD = 10
    const val PUBLIC_THREAD = 11
    const val PRIVATE_THREAD = 12
    const val STAGE = 13
    const val DIRECTORY = 14
    const val FORUM = 15
    const val MEDIA = 16
    const val LINK = 998
    const val NOTES = 999
}

@Serializable
data class User(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    val username: String = "",
    val globalName: String? = null,
    val discriminator: String? = null,
    val avatar: String? = null,
    val bot: Boolean = false,
    val system: Boolean = false,
    val banner: String? = null,
    val accentColor: Long? = null,
    val publicFlags: Long = 0,
    val pronouns: String? = null,
    val bio: String? = null,
) {
    /** The name people see: the display name, else the username. */
    fun displayName(): String = globalName?.takeIf { it.isNotEmpty() } ?: username

    /** "alex", or "alex#0042" when the server shows tags (as FluxCtrl for Linux). */
    fun tag(): String = discriminator?.takeIf { it != "0" && it != "0000" && it.isNotEmpty() }?.let { "$username#$it" } ?: username
}

@Serializable
data class Member(
    val user: User? = null,
    @Serializable(with = OptIdSerializer::class) val userId: Long? = null,
    val nick: String? = null,
    val avatar: String? = null,
    @Serializable(with = IdListSerializer::class) val roles: List<Long> = emptyList(),
    val joinedAt: String? = null,
    val communicationDisabledUntil: String? = null,
    val pending: Boolean = false,
) {
    fun id(): Long = user?.id ?: userId ?: 0
}

@Serializable
data class RoleColors(val primaryColor: Long = 0, val secondaryColor: Long? = null)

@Serializable
data class Role(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    val name: String = "",
    val color: Long = 0,
    val colors: RoleColors? = null,
    val position: Long = 0,
    @Serializable(with = BitsSerializer::class) val permissions: Long = 0,
    val hoist: Boolean = false,
    val managed: Boolean = false,
    val mentionable: Boolean = false,
    val icon: String? = null,
    val unicodeEmoji: String? = null,
) {
    fun colour(): Long = colors?.primaryColor?.takeIf { it != 0L } ?: color
}

@Serializable
data class Overwrite(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    /** 0 a role, 1 a member. */
    @SerialName("type") val kind: Int = 0,
    @Serializable(with = BitsSerializer::class) val allow: Long = 0,
    @Serializable(with = BitsSerializer::class) val deny: Long = 0,
)

@Serializable
data class ThreadMetadata(
    val archived: Boolean = false,
    val locked: Boolean = false,
    val archiveTimestamp: String? = null,
    val autoArchiveDuration: Int = 0,
    val createTimestamp: String? = null,
)

@Serializable
data class ForumTag(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    val name: String = "",
    @Serializable(with = OptIdSerializer::class) val emojiId: Long? = null,
    val emojiName: String? = null,
    val moderated: Boolean = false,
)

@Serializable
data class Channel(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    @SerialName("type") val kind: Int = 0,
    @Serializable(with = OptIdSerializer::class) val guildId: Long? = null,
    val position: Long = 0,
    val permissionOverwrites: List<Overwrite> = emptyList(),
    val name: String? = null,
    val topic: String? = null,
    val nsfw: Boolean = false,
    @Serializable(with = OptIdSerializer::class) val lastMessageId: Long? = null,
    @Serializable(with = OptIdSerializer::class) val parentId: Long? = null,
    @Serializable(with = IdListSerializer::class) val recipientIds: List<Long> = emptyList(),
    val recipients: List<User> = emptyList(),
    val icon: String? = null,
    @Serializable(with = OptIdSerializer::class) val ownerId: Long? = null,
    val lastPinTimestamp: String? = null,
    val rateLimitPerUser: Int = 0,
    val threadMetadata: ThreadMetadata? = null,
    val memberCount: Int = 0,
    val messageCount: Int = 0,
    val availableTags: List<ForumTag> = emptyList(),
    @Serializable(with = IdListSerializer::class) val appliedTags: List<Long> = emptyList(),
    val flags: Long = 0,
    val bitrate: Int = 0,
    val userLimit: Int = 0,
    /** A link channel's address. */
    val url: String? = null,
    /** Fluxer's peer-to-peer-only voice. */
    val rtcP2p: Boolean = false,
) {
    fun isThread() = kind == ChannelType.ANNOUNCEMENT_THREAD || kind == ChannelType.PUBLIC_THREAD || kind == ChannelType.PRIVATE_THREAD
    fun isPrivate() = kind == ChannelType.DM || kind == ChannelType.GROUP_DM || kind == ChannelType.NOTES
    fun isVoice() = kind == ChannelType.VOICE || kind == ChannelType.STAGE

    /** Forum and media channels: only threads ("posts") inside. */
    fun isThreadOnly() = kind == ChannelType.FORUM || kind == ChannelType.MEDIA

    /** Messages can be read here (text, announcements, threads, DMs; voice channels' text chat). */
    fun hasMessages() = kind != ChannelType.CATEGORY && kind != ChannelType.FORUM && kind != ChannelType.MEDIA && kind != ChannelType.DIRECTORY && kind != ChannelType.LINK
}

@Serializable
data class Emoji(
    @Serializable(with = OptIdSerializer::class) val id: Long? = null,
    val name: String? = null,
    val animated: Boolean = false,
    val available: Boolean? = null,
    @Serializable(with = IdListSerializer::class) val roles: List<Long> = emptyList(),
) {
    /** The form used in reaction URLs: "name:id" for custom emoji, the character itself otherwise. */
    fun apiName(): String = if (id != null) "${name ?: "_"}:$id" else name.orEmpty()

    /** The form used in messages: <:name:id> or <a:name:id>, or the character. */
    fun messageForm(): String = if (id != null) "<${if (animated) "a" else ""}:${name ?: "_"}:$id>" else name.orEmpty()

    fun same(o: Emoji): Boolean = when {
        id != null && o.id != null -> id == o.id
        id == null && o.id == null -> name == o.name
        else -> false
    }
}

@Serializable
data class StickerItem(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    val name: String = "",
    /** 1 PNG, 2 APNG, 3 Lottie, 4 GIF. */
    val formatType: Int = 0,
    val description: String? = null,
)

@Serializable
data class Attachment(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    val filename: String = "",
    val size: Long = 0,
    val url: String = "",
    val proxyUrl: String = "",
    val contentType: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val description: String? = null,
    val durationSecs: Double? = null,
    val waveform: String? = null,
    val flags: Long = 0,
) {
    fun isImage() = contentType?.startsWith("image/") == true || (width != null && !isVideo())
    fun isVideo() = contentType?.startsWith("video/") == true
    fun isAudio() = contentType?.startsWith("audio/") == true
    fun isSpoiler() = filename.startsWith("SPOILER_") || flags and (1L shl 3) != 0L
}

@Serializable
data class EmbedMedia(val url: String = "", val proxyUrl: String? = null, val width: Int? = null, val height: Int? = null)

@Serializable
data class EmbedFooter(val text: String = "", val iconUrl: String? = null, val proxyIconUrl: String? = null)

@Serializable
data class EmbedAuthor(val name: String = "", val url: String? = null, val iconUrl: String? = null, val proxyIconUrl: String? = null)

@Serializable
data class EmbedProvider(val name: String? = null, val url: String? = null)

@Serializable
data class EmbedField(val name: String = "", val value: String = "", val inline: Boolean = false)

@Serializable
data class Embed(
    val title: String? = null,
    @SerialName("type") val kind: String? = null,
    val description: String? = null,
    val url: String? = null,
    val timestamp: String? = null,
    val color: Long? = null,
    val footer: EmbedFooter? = null,
    val image: EmbedMedia? = null,
    val thumbnail: EmbedMedia? = null,
    val video: EmbedMedia? = null,
    val provider: EmbedProvider? = null,
    val author: EmbedAuthor? = null,
    val fields: List<EmbedField> = emptyList(),
)

@Serializable
data class ReactionCounts(val burst: Int = 0, val normal: Int = 0)

@Serializable
data class Reaction(
    val count: Int = 0,
    val countDetails: ReactionCounts = ReactionCounts(),
    val me: Boolean = false,
    val meBurst: Boolean = false,
    val emoji: Emoji = Emoji(),
)

@Serializable
data class MessageReference(
    /** 0 a reply, 1 a forward. */
    @SerialName("type") val kind: Int = 0,
    @Serializable(with = OptIdSerializer::class) val messageId: Long? = null,
    @Serializable(with = OptIdSerializer::class) val channelId: Long? = null,
    @Serializable(with = OptIdSerializer::class) val guildId: Long? = null,
)

@Serializable
data class InteractionInfo(val name: String? = null, val user: User? = null, @SerialName("type") val kind: Int = 0)

@Serializable
data class PollMedia(val text: String? = null, val emoji: Emoji? = null)

@Serializable
data class PollAnswer(val answerId: Int = 0, val pollMedia: PollMedia = PollMedia())

@Serializable
data class PollCount(val id: Int = 0, val count: Int = 0, val meVoted: Boolean = false)

@Serializable
data class PollResults(val isFinalized: Boolean = false, val answerCounts: List<PollCount> = emptyList())

@Serializable
data class Poll(
    val question: PollMedia = PollMedia(),
    val answers: List<PollAnswer> = emptyList(),
    val expiry: String? = null,
    val allowMultiselect: Boolean = false,
    val results: PollResults? = null,
)

/** A forwarded message's copy. */
@Serializable
data class Snapshot(val message: SnapshotMessage = SnapshotMessage())

@Serializable
data class SnapshotMessage(
    val content: String = "",
    val timestamp: String = "",
    val attachments: List<Attachment> = emptyList(),
    val embeds: List<Embed> = emptyList(),
    val stickerItems: List<StickerItem> = emptyList(),
)

object MessageFlags {
    const val CROSSPOSTED = 1L shl 0
    const val SUPPRESS_EMBEDS = 1L shl 2
    const val EPHEMERAL = 1L shl 6
    const val LOADING = 1L shl 7
    const val SUPPRESS_NOTIFICATIONS = 1L shl 12
    const val VOICE_MESSAGE = 1L shl 13
    const val COMPONENTS_V2 = 1L shl 15
}

@Serializable
data class Message(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    @Serializable(with = IdSerializer::class) val channelId: Long = 0,
    @Serializable(with = OptIdSerializer::class) val guildId: Long? = null,
    val author: User = User(),
    val member: Member? = null,
    val content: String = "",
    val timestamp: String = "",
    val editedTimestamp: String? = null,
    val tts: Boolean = false,
    val mentionEveryone: Boolean = false,
    val mentionHere: Boolean = false,
    val mentions: List<User> = emptyList(),
    @Serializable(with = IdListSerializer::class) val mentionRoles: List<Long> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
    val embeds: List<Embed> = emptyList(),
    val reactions: List<Reaction> = emptyList(),
    val pinned: Boolean = false,
    @SerialName("type") val kind: Int = 0,
    val flags: Long = 0,
    val messageReference: MessageReference? = null,
    val referencedMessage: Message? = null,
    @kotlinx.serialization.json.JsonNames("stickers") val stickerItems: List<StickerItem> = emptyList(),
    val components: List<JsonElement> = emptyList(),
    val interactionMetadata: InteractionInfo? = null,
    val interaction: InteractionInfo? = null,
    val thread: Channel? = null,
    val poll: Poll? = null,
    @Serializable(with = OptIdSerializer::class) val webhookId: Long? = null,
    @Serializable(with = OptIdSerializer::class) val applicationId: Long? = null,
    @Serializable(with = AnyJsonSerializer::class) val nonce: JsonElement? = null,
    val messageSnapshots: List<Snapshot> = emptyList(),
    @Serializable(with = AnyJsonSerializer::class) val call: JsonElement? = null,
) {
    /** The JSON it came as (partial updates are laid over it). */
    @Transient
    var raw: JsonObject? = null

    fun timeMs(): Long = Snowflake.timeMs(id)

    /** The nonce as text (it comes back as a string or a number). */
    fun nonceStr(): String? = (nonce as? JsonPrimitive)?.content

    /** Plain messages and replies (the rest are system messages: joins, pins, calls, boosts…). */
    fun isRegular() = kind == 0 || kind == 19 || kind == 20 || kind == 23

    fun mentionsUser(id: Long) = mentions.any { it.id == id }

    fun toJson(): JsonObject = raw ?: DJson.encodeToJsonElement(serializer(), this).jsonObject

    companion object {
        fun parse(e: JsonElement?): Message? {
            val o = e as? JsonObject ?: return null
            return runCatching { DJson.decodeFromJsonElement(serializer(), o) }.getOrNull()?.also { it.raw = o }
        }
    }
}

@Serializable
data class ReadState(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    val readStateType: Int = 0,
    @Serializable(with = OptIdSerializer::class) var lastMessageId: Long? = null,
    var mentionCount: Int = 0,
    val lastPinTimestamp: String? = null,
    val flags: Long = 0,
    val lastViewed: Long? = null,
)

@Serializable
data class MuteConfig(val endTime: String? = null, val selectedTimeWindow: Long? = null)

@Serializable
data class ChannelOverride(
    @Serializable(with = IdSerializer::class) val channelId: Long = 0,
    val collapsed: Boolean = false,
    /** 0 all messages, 1 only mentions, 2 nothing, 3 the server's default. */
    val messageNotifications: Int = 3,
    val muted: Boolean = false,
    val muteConfig: MuteConfig? = null,
    val flags: Long = 0,
)

@Serializable
data class UserGuildSettings(
    /** null: the settings for DMs. */
    @Serializable(with = OptIdSerializer::class) val guildId: Long? = null,
    /** 0 all messages, 1 only mentions, 2 nothing, 3 the server's default. */
    val messageNotifications: Int = 3,
    val muted: Boolean = false,
    val muteConfig: MuteConfig? = null,
    val suppressEveryone: Boolean = false,
    val suppressRoles: Boolean = false,
    val mobilePush: Boolean = true,
    val hideMutedChannels: Boolean = false,
    val muteScheduledEvents: Boolean = false,
    val notifyHighlights: Int = 0,
    val flags: Long = 0,
    val channelOverrides: List<ChannelOverride> = emptyList(),
    val version: Long = 0,
)

@Serializable
data class Activity(
    val name: String = "",
    @SerialName("type") val kind: Int = 0,
    val state: String? = null,
    val details: String? = null,
    val emoji: Emoji? = null,
)

@Serializable
data class Presence(
    val status: String = "",
    val activities: List<Activity> = emptyList(),
    @Serializable(with = AnyJsonSerializer::class) val clientStatus: JsonElement? = null,
    @Serializable(with = AnyJsonSerializer::class) val customStatus: JsonElement? = null,
    val mobile: Boolean = false,
) {
    /** The custom status (Fluxer's custom_status, as an activity). */
    fun customStatus(): Activity? = UserSettings.customStatus(customStatus)?.takeIf { it.active() }?.let { c ->
        Activity(name = "Custom Status", kind = 4, state = c.text.ifEmpty { null }, emoji = if (c.emojiName.isNotEmpty() || c.emojiId != 0L) Emoji(c.emojiId.takeIf { it != 0L }, c.emojiName) else null)
    } ?: activities.firstOrNull { it.kind == 4 }

    /** What they're doing ("Playing X", "Listening to Y") without the custom status. */
    fun activity(): Activity? = activities.firstOrNull { it.kind != 4 }

    fun onMobile() = mobile || clientStatus["mobile"] != null
}

@Serializable
data class Relationship(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    /** 1 friend, 2 blocked, 3 incoming request, 4 outgoing request, 5 implicit. */
    @SerialName("type") val kind: Int = 0,
    val user: User? = null,
    @Serializable(with = OptIdSerializer::class) val userId: Long? = null,
    val nickname: String? = null,
)

@Serializable
data class VoiceState(
    @Serializable(with = OptIdSerializer::class) val channelId: Long? = null,
    val connectionId: String? = null,
    @Serializable(with = IdSerializer::class) val userId: Long = 0,
    @Serializable(with = OptIdSerializer::class) val guildId: Long? = null,
    val selfMute: Boolean = false,
    val selfDeaf: Boolean = false,
    val selfVideo: Boolean = false,
    val selfStream: Boolean? = null,
)

/** A slash command, as the application command index lists it. */
@Serializable
data class Command(
    @Serializable(with = IdSerializer::class) val id: Long = 0,
    @Serializable(with = IdSerializer::class) val applicationId: Long = 0,
    @Serializable(with = IdSerializer::class) val version: Long = 0,
    @SerialName("type") val kind: Int = 0,
    val name: String = "",
    val description: String = "",
    val options: List<CommandOption> = emptyList(),
    val dmPermission: Boolean? = null,
)

@Serializable
data class CommandOption(
    /** 1 sub command, 2 group, 3 string, 4 integer, 5 boolean, 6 user, 7 channel, 8 role, 9 mentionable, 10 number, 11 attachment. */
    @SerialName("type") val kind: Int = 0,
    val name: String = "",
    val description: String = "",
    val required: Boolean = false,
    val choices: List<CommandChoice> = emptyList(),
    val options: List<CommandOption> = emptyList(),
    val autocomplete: Boolean = false,
)

@Serializable
data class CommandChoice(val name: String = "", @Serializable(with = AnyJsonSerializer::class) val value: JsonElement? = null)

@Serializable
data class Application(@Serializable(with = IdSerializer::class) val id: Long = 0, val name: String = "", val icon: String? = null)

@Serializable
data class CommandIndex(val applicationCommands: List<Command> = emptyList(), val applications: List<Application> = emptyList())

/** A user's profile (GET /users/{id}/profile). */
@Serializable
data class Profile(
    val user: User = User(),
    val userProfile: ProfileExtra? = null,
    val guildMember: Member? = null,
    val guildMemberProfile: ProfileExtra? = null,
    val mutualGuilds: List<MutualGuild> = emptyList(),
    val mutualFriends: List<User> = emptyList(),
    val premiumSince: String? = null,
)

@Serializable
data class ProfileExtra(val bio: String? = null, val pronouns: String? = null, val accentColor: Long? = null, val banner: String? = null)

@Serializable
data class MutualGuild(@Serializable(with = IdSerializer::class) val id: Long = 0, val nick: String? = null)

/** Parses an ISO 8601 time ("2024-01-02T03:04:05.678000+00:00") to Unix milliseconds. */
fun parseTimeMs(s: String?): Long? {
    if (s == null || s.length < 19) return null
    fun num(a: Int, l: Int): Long? = s.substring(a, a + l).toLongOrNull()
    val y = num(0, 4) ?: return null
    val mo = num(5, 2) ?: return null
    val d = num(8, 2) ?: return null
    val h = num(11, 2) ?: return null
    val mi = num(14, 2) ?: return null
    val se = num(17, 2) ?: return null
    var rest = s.substring(19)
    var ms = 0L
    if (rest.startsWith(".")) {
        val digits = rest.drop(1).takeWhile { it.isDigit() }
        ms = digits.padEnd(3, '0').take(3).toLongOrNull() ?: 0
        rest = rest.drop(1 + digits.length)
    }
    var offset = 0L
    val sign = rest.firstOrNull()
    if (sign == '+' || sign == '-') {
        val oh = rest.getOrNull(1)?.let { rest.substring(1, minOf(3, rest.length)).toLongOrNull() } ?: 0
        val om = if (rest.length >= 6) rest.substring(4, 6).toLongOrNull() ?: 0 else 0
        offset = (oh * 60 + om) * 60 * if (sign == '-') -1 else 1
    }
    // Days from the civil date (Howard Hinnant's algorithm).
    val yy = if (mo <= 2) y - 1 else y
    val mm = if (mo <= 2) mo + 9 else mo - 3
    val era = (if (yy >= 0) yy else yy - 399) / 400
    val yoe = yy - era * 400
    val doy = (153 * mm + 2) / 5 + d - 1
    val doe = yoe * 365 + yoe / 4 - yoe / 100 + doy
    val days = era * 146097 + doe - 719468
    return ((days * 86400 + h * 3600 + mi * 60 + se) - offset) * 1000 + ms
}

inline fun <reified T> decode(e: JsonElement?): T? = if (e == null) null else runCatching { DJson.decodeFromJsonElement<T>(e) }.getOrNull()
