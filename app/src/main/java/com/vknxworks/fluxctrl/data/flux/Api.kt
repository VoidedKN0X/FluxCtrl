package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

/** The HTTP API calls FluxCtrl makes (docs.fluxer.com/http-api), as FluxCtrl for Linux makes them. */

/** Percent-encoding for a path segment (unreserved characters kept). */
fun enc(s: String): String {
    val out = StringBuilder()
    for (b in s.toByteArray(Charsets.UTF_8)) {
        val c = b.toInt() and 0xFF
        if (c in 'A'.code..'Z'.code || c in 'a'.code..'z'.code || c in '0'.code..'9'.code || c == '-'.code || c == '_'.code || c == '.'.code || c == '~'.code) out.append(c.toChar())
        else out.append('%').append("%02X".format(c))
    }
    return out.toString()
}

private inline fun <reified T> parseOrThrow(v: JsonElement): T = runCatching { DJson.decodeFromJsonElement<T>(v) }.getOrElse { throw ApiError.Decode(it.message ?: "decode") }

/** Which messages to fetch. */
sealed interface Around {
    data object Latest : Around
    data class Before(val id: Long) : Around
    data class After(val id: Long) : Around
    data class At(val id: Long) : Around
}

/** What a new message replies to. */
data class ReplyTo(val messageId: Long, val channelId: Long, val guildId: Long?, val mention: Boolean)

data class SearchPage(val total: Long, val messages: List<Message>, val indexing: Boolean = false)

data class ThreadPage(val threads: List<Channel>, val firstMessages: List<Message>, val hasMore: Boolean, val total: Long)

data class Pin(val message: Message, val pinnedAt: String?)

/** A message of ours, whole: sent, and when it didn't go ([error]: why) sent again exactly as it was. */
data class Unsent(val text: String, val reply: ReplyTo? = null, val files: List<Upload> = emptyList(), val silent: Boolean = false, val error: Throwable? = null)

suspend fun Rest.me(): User = parseOrThrow(get("/users/@me"))

suspend fun Rest.messages(channel: Long, at: Around, limit: Int): List<Message> {
    val q = when (at) {
        Around.Latest -> ""
        is Around.Before -> "&before=${at.id}"
        is Around.After -> "&after=${at.id}"
        is Around.At -> "&around=${at.id}"
    }
    return get("/channels/$channel/messages?limit=$limit$q").arr().mapNotNull { Message.parse(it) }
}

/** Sends a message: content, nonce, the reply, files as multipart (payload_json + files[i]). */
suspend fun Rest.send(channel: Long, content: String, reply: ReplyTo?, files: List<Upload>, stickerIds: List<Long>, silent: Boolean, nonce: String): Message? {
    val body = linkedMapOf<String, Any?>("content" to content, "nonce" to nonce)
    if (silent) body["flags"] = MessageFlags.SUPPRESS_NOTIFICATIONS
    if (reply != null) {
        val mr = linkedMapOf<String, Any?>("channel_id" to reply.channelId.toString(), "message_id" to reply.messageId.toString(), "type" to 0)
        reply.guildId?.let { mr["guild_id"] = it.toString() }
        body["message_reference"] = mr
        if (!reply.mention) body["allowed_mentions"] = mapOf("parse" to listOf("users", "roles", "everyone"), "replied_user" to false)
    }
    if (stickerIds.isNotEmpty()) body["sticker_ids"] = stickerIds.map { it.toString() }
    val path = "/channels/$channel/messages"
    val v = if (files.isEmpty()) post(path, toJson(body)) else {
        body["attachments"] = files.mapIndexed { i, f -> linkedMapOf<String, Any?>("id" to i, "filename" to f.name()).also { a -> f.description?.let { a["description"] = it } } }
        request("POST", path, Rest.Body.Multipart(toJson(body), files))
    }
    return Message.parse(v)
}

suspend fun Rest.edit(channel: Long, message: Long, content: String): Message? = Message.parse(patch("/channels/$channel/messages/$message", jsonOf("content" to content)))

suspend fun Rest.deleteMessage(channel: Long, message: Long) {
    delete("/channels/$channel/messages/$message")
}

suspend fun Rest.react(channel: Long, message: Long, emoji: Emoji, add: Boolean) {
    val p = "/channels/$channel/messages/$message/reactions/${enc(emoji.apiName())}/@me"
    if (add) put(p) else delete(p)
}

/** Who reacted with [emoji] (the first 100). */
suspend fun Rest.reactions(channel: Long, message: Long, emoji: Emoji): List<User> =
    parseOrThrow(get("/channels/$channel/messages/$message/reactions/${enc(emoji.apiName())}?limit=100"))

suspend fun Rest.typing(channel: Long) {
    post("/channels/$channel/typing")
}

/** Marks [channel] read up to [message]. */
suspend fun Rest.ack(channel: Long, message: Long) {
    post("/read-states/ack", jsonOf("read_states" to listOf(mapOf("channel_id" to channel.toString(), "message_id" to message.toString()))))
}

/** Marks many channels read at once (a community's "Mark all read"). */
suspend fun Rest.ackBulk(list: List<Pair<Long, Long>>) {
    if (list.isEmpty()) return
    post("/read-states/ack-bulk", jsonOf("read_states" to list.map { (c, m) -> mapOf("channel_id" to c.toString(), "message_id" to m.toString()) }))
}

/** Marks it unread from a message on (the message before it is the last read one). */
suspend fun Rest.markUnread(channel: Long, before: Long) {
    post("/read-states/ack", jsonOf("read_states" to listOf(mapOf("channel_id" to channel.toString(), "message_id" to before.toString(), "manual" to true))))
}

suspend fun Rest.pins(channel: Long): List<Pin> {
    val v = get("/channels/$channel/messages/pins?limit=50")
    val items = (v["items"] as? JsonArray) ?: v.arr()
    return items.mapNotNull { p -> val m = p["message"] ?: p; Message.parse(m)?.let { Pin(it, p["pinned_at"].str()) } }
}

suspend fun Rest.ackPins(channel: Long) {
    post("/channels/$channel/pins/ack")
}

suspend fun Rest.setPinned(channel: Long, message: Long, pinned: Boolean) {
    val p = "/channels/$channel/pins/$message"
    if (pinned) put(p) else delete(p)
}

/**
 * Searches messages: in a channel, a community or everywhere (scope all), with "has" filters (image, file, link…).
 * [page] counts from 1.
 */
suspend fun Rest.search(guild: Long?, channel: Long?, everywhere: Boolean, query: String, has: String?, page: Int): SearchPage {
    val body = linkedMapOf<String, Any?>("hits_per_page" to 25, "page" to page)
    if (query.isNotEmpty()) body["content"] = query
    if (has != null) body["has"] = listOf(has)
    when {
        everywhere -> body["scope"] = "all"
        channel != null -> {
            body["context_channel_id"] = channel.toString()
            if (guild != null) {
                body["context_guild_id"] = guild.toString()
                body["channel_ids"] = listOf(channel.toString())
            }
        }
        guild != null -> body["context_guild_id"] = guild.toString()
        else -> body["scope"] = "all"
    }
    val v = post("/search/messages", toJson(body))
    if (v["indexing"].bool() == true) return SearchPage(0, emptyList(), indexing = true)
    return SearchPage(v["total"].long() ?: 0, v["messages"].arr().mapNotNull { Message.parse(it) })
}

/** Recent messages that mention you (the inbox). */
suspend fun Rest.mentions(): List<Message> = get("/users/@me/mentions?limit=50").arr().mapNotNull { Message.parse(it) }

/** Your saved messages (the inbox's other half). */
suspend fun Rest.savedMessages(): List<Message> = get("/users/@me/saved-messages?limit=50").arr().mapNotNull { Message.parse(it["message"] ?: it) }

suspend fun Rest.saveMessage(channel: Long, message: Long) {
    post("/users/@me/saved-messages", jsonOf("channel_id" to channel.toString(), "message_id" to message.toString()))
}

suspend fun Rest.profile(user: Long, guild: Long?): Profile =
    parseOrThrow(get("/users/$user/profile?${guild?.let { "guild_id=$it&" } ?: ""}with_mutual_guilds=true&with_mutual_friends=true"))

/** Opens (or finds) the direct message with [user]; the channel's JSON. */
suspend fun Rest.openDm(user: Long): JsonElement = post("/users/@me/channels", jsonOf("recipient_id" to user.toString()))

/** A new group with these people; the channel's JSON. */
suspend fun Rest.openGroup(users: List<Long>): JsonElement = post("/users/@me/channels", jsonOf("recipients" to users.map { it.toString() }))

suspend fun Rest.addRecipient(channel: Long, user: Long) {
    put("/channels/$channel/recipients/$user")
}

/** Closes a direct message or leaves a group. */
suspend fun Rest.closeChannel(channel: Long) {
    delete("/channels/$channel")
}

suspend fun Rest.pinDm(channel: Long, pinned: Boolean) {
    val p = "/users/@me/channels/$channel/pin"
    if (pinned) put(p) else delete(p)
}

/** The latest message of each conversation (the chat list's previews): channel → message. */
suspend fun Rest.preload(channels: List<Long>): Map<Long, Message> {
    val v = post("/users/@me/preload-messages", jsonOf("channels" to channels.map { it.toString() })) as? JsonObject ?: return emptyMap()
    return v.mapNotNull { (k, m) -> k.toLongOrNull()?.let { id -> Message.parse(m)?.takeIf { it.id != 0L }?.let { id to it } } }.toMap()
}

/** Threads (posts) of a channel, newest activity first. */
suspend fun Rest.threads(channel: Long, archived: Boolean, offset: Int): ThreadPage {
    val v = get("/channels/$channel/threads/search?archived=$archived&limit=25${if (offset > 0) "&offset=$offset" else ""}")
    return ThreadPage(
        threads = v["threads"]?.let { decode<List<Channel>>(it) } ?: emptyList(),
        firstMessages = v["first_messages"].arr().mapNotNull { Message.parse(it) },
        hasMore = v["has_more"].bool() ?: false,
        total = v["total_results"].long() ?: 0,
    )
}

/** A new forum post (a thread with its first message); the thread's JSON. */
suspend fun Rest.newPost(forum: Long, title: String, content: String): JsonElement =
    post("/channels/$forum/threads", jsonOf("name" to title, "message" to mapOf("content" to content)))

/** A new thread, from a message or on its own; the thread's JSON. */
suspend fun Rest.newThread(channel: Long, message: Long?, name: String): JsonElement =
    if (message != null) post("/channels/$channel/messages/$message/threads", jsonOf("name" to name))
    else post("/channels/$channel/threads", jsonOf("name" to name, "type" to 11))

suspend fun Rest.joinThread(thread: Long, join: Boolean) {
    val p = "/channels/$thread/thread-members/@me"
    if (join) put(p) else delete(p)
}

suspend fun Rest.channel(id: Long): JsonElement = get("/channels/$id")

/** Changes your notification settings for a community (null: for direct messages); the new settings' JSON. */
suspend fun Rest.guildSettings(guild: Long?, body: JsonElement): JsonElement = patch("/users/@me/guilds/${guild?.toString() ?: "@me"}/settings", body)

/** Your account settings (status, custom status). */
suspend fun Rest.userSettings(body: JsonElement): JsonElement = patch("/users/@me/settings", body)

/** Signs this session out: the server ends it. */
suspend fun Rest.logout() {
    post("/auth/logout")
}

suspend fun Rest.vote(channel: Long, message: Long, answers: List<Int>) {
    put("/channels/$channel/polls/$message/answers/@me", jsonOf("answer_ids" to answers.map { it.toString() }))
}

/** What an invite leads to. */
suspend fun Rest.invite(code: String): JsonElement = get("/invites/${enc(code)}")

suspend fun Rest.acceptInvite(code: String): JsonElement = post("/invites/${enc(code)}")

/** A new invite link to a channel (valid for a week); its code. */
suspend fun Rest.createInvite(channel: Long): String? = post("/channels/$channel/invites", jsonOf("max_age" to 604800))["code"].str()

suspend fun Rest.leaveGuild(guild: Long) {
    delete("/users/@me/guilds/$guild")
}

// ---------- People ----------

/** A friend request by username (optionally "name#0042"). */
suspend fun Rest.addFriend(input: String) {
    val name = input.substringBefore('#').trim()
    val disc = input.substringAfter('#', "").trim()
    val body = linkedMapOf<String, Any?>("username" to name)
    if (disc.isNotEmpty()) body["discriminator"] = disc
    post("/users/@me/relationships", toJson(body))
}

/** Accepts a request or sends one (PUT), or blocks ([type] 2). */
suspend fun Rest.putRelationship(user: Long, type: Int? = null) {
    put("/users/@me/relationships/$user", type?.let { jsonOf("type" to it) })
}

/** Declines, cancels, unfriends or unblocks. */
suspend fun Rest.removeRelationship(user: Long) {
    delete("/users/@me/relationships/$user")
}

suspend fun Rest.setNote(user: Long, note: String) {
    put("/users/@me/notes/$user", jsonOf("note" to note.ifEmpty { null }))
}

// ---------- Calls ----------

suspend fun Rest.ring(channel: Long) {
    post("/channels/$channel/call/ring")
}

suspend fun Rest.stopRinging(channel: Long, me: Long) {
    post("/channels/$channel/call/stop-ringing", jsonOf("recipients" to listOf(me.toString())))
}

// ---------- Sign-in ----------

/** Signs in with email or username and password (the proof of work is solved by [Rest.request]). */
suspend fun Rest.login(login: String, password: String): JsonElement =
    request("POST", "/auth/login", Rest.Body.Json(jsonOf("login" to login, "password" to password)), mapOf("X-Fluxer-Client-Properties" to Rest.clientProperties()))

suspend fun Rest.loginTotp(ticket: String, code: String): JsonElement = post("/auth/login/mfa/totp", jsonOf("code" to code, "ticket" to ticket))

suspend fun Rest.ipResend(ticket: String) {
    post("/auth/ip-authorization/resend", jsonOf("ticket" to ticket))
}

suspend fun Rest.ipPoll(ticket: String): JsonElement = get("/auth/ip-authorization/poll?ticket=${enc(ticket)}")

suspend fun Rest.forgot(email: String) {
    post("/auth/forgot", jsonOf("email" to email))
}

suspend fun Rest.register(body: Map<String, Any?>): JsonElement = post("/auth/register", toJson(body))

// ---------- Addresses ----------

/** A still PNG of a user's picture, or null when they have none (the app shows initials then). */
fun avatarUrl(i: Instance, user: User, size: Int): String? =
    user.avatar?.takeIf { it.isNotEmpty() }?.let { "${i.media}/avatars/${user.id}/$it.png?size=$size&animated=false" }

fun memberAvatarUrl(i: Instance, guild: Long, user: Long, hash: String, size: Int) = "${i.media}/guilds/$guild/users/$user/avatars/$hash.png?size=$size&animated=false"
fun guildIconUrl(i: Instance, guild: Long, hash: String, size: Int) = "${i.media}/icons/$guild/$hash.png?size=$size&animated=false"
fun channelIconUrl(i: Instance, channel: Long, hash: String, size: Int) = "${i.media}/icons/$channel/$hash.png?size=$size&animated=false"
fun emojiUrl(i: Instance, id: Long, size: Int, animated: Boolean = false) = "${i.media}/emojis/$id.${if (animated) "gif" else "png"}?size=$size&animated=$animated"
fun stickerUrl(i: Instance, s: StickerItem) = "${i.media}/stickers/${s.id}.png?size=160&animated=false"
fun bannerUrl(i: Instance, user: Long, hash: String) = "${i.media}/banners/$user/$hash.png?size=600&animated=false"

/** A still, size-limited version of an attachment or proxied picture. */
fun previewUrl(url: String, w: Int, h: Int): String {
    val sep = if (url.contains('?')) '&' else '?'
    val lower = url.lowercase().substringBefore('?')
    val format = if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) "jpeg" else "png"
    return "$url${sep}width=$w&format=$format"
}

/** A video's first frame. */
fun videoThumbUrl(url: String) = "$url${if (url.contains('?')) '&' else '?'}format=jpeg"

/** The JSON of an object, for re-applying HTTP answers to the store. */
fun JsonElement.asObject(): JsonObject? = this as? JsonObject
