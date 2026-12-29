package com.vknxworks.fluxctrl.data.flux

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Everything the Gateway tells FluxCtrl, kept up to date: servers with their channels, roles and emoji; DMs; users,
 * members and presences; read states (unread and mention counts) and your notification settings, worked out the
 * way Fluxer's clients do; recent messages of the channels you opened; typing; member lists; calls. Pure data: the
 * app applies events (on the main thread) and redraws what the returned changes name. A port of FluxCtrl for
 * Linux's state.rs (same rules, same tests).
 */
class Guild(
    val id: Long,
    var name: String = "",
    var icon: String? = null,
    var ownerId: Long? = null,
    /** The server's default notification level (0 all, 1 mentions). */
    var defaultNotifications: Int = 0,
    var joinedAt: String? = null,
    var memberCount: Long = 0,
    var large: Boolean = false,
    var unavailable: Boolean = false,
    val channels: MutableList<Long> = mutableListOf(),
    var roles: List<Role> = emptyList(),
    var emojis: List<Emoji> = emptyList(),
    var stickers: List<StickerItem> = emptyList(),
    var description: String? = null,
)

sealed interface MsgChange {
    data class New(val id: Long) : MsgChange
    data class Edit(val id: Long) : MsgChange
    data class Delete(val id: Long) : MsgChange
    data class Reactions(val id: Long) : MsgChange

    /** Many at once (bulk delete, poll votes…): redraw the list. */
    data object Many : MsgChange
}

sealed interface Change {
    /** A new READY: everything. */
    data object Everything : Change

    /** The server list (joined, left, renamed, folders). */
    data object Guilds : Change

    /** A server's channels, roles or emoji. */
    data class GuildC(val id: Long) : Change

    /** One channel's details (name, topic…). */
    data class ChannelC(val id: Long) : Change

    /** The DM list. */
    data object Private : Change
    data class Messages(val channel: Long, val change: MsgChange) : Change

    /** A channel's unread or mention count. */
    data class Unread(val channel: Long) : Change
    data class Typing(val channel: Long) : Change
    data class PresenceC(val user: Long) : Change
    data class UserC(val user: Long) : Change
    data class MemberList(val guild: Long) : Change

    /** Members came in (names and colours of authors can be shown now). */
    data class Members(val guild: Long) : Change

    /** Your settings (status, folders, notification settings). */
    data object Settings : Change
    data object Relationships : Change

    /** A call in a DM started, changed or ended. */
    data class Call(val channel: Long) : Change
    data class Voice(val guild: Long?) : Change

    /** A slash command failed or needs a reply only you see. */
    data class Interaction(val what: String) : Change
}

class ChannelMessages(
    /** Oldest first. */
    var list: MutableList<Message> = mutableListOf(),
    /** There are older messages than the first one here. */
    var moreBefore: Boolean = false,
    /** The newest messages are here (not a window around an older one). */
    var atLatest: Boolean = false,
) {
    /** Something from the server is here, not only messages of ours that didn't go. */
    val loaded: Boolean get() = atLatest || list.any { it.id != 0L }
}

sealed interface ListItem {
    data class Group(val id: String, val count: Int) : ListItem
    data class MemberItem(val user: Long) : ListItem
}

class MemberListState(val guild: Long, val id: String, var memberCount: Int = 0, var onlineCount: Int = 0, val items: MutableList<ListItem?> = mutableListOf())

data class CallState(val channel: Long, val ringing: List<Long>, val messageId: Long?)

/** One section of a server's channel list. */
data class Section(val category: Channel?, val channels: List<Channel>)

/** A server or a folder of servers in the server list. */
sealed interface GuildEntry {
    data class G(val id: Long) : GuildEntry
    data class Folder(val id: Long, val name: String?, val color: Long?, val guilds: List<Long>) : GuildEntry
}

/** Why a message notifies (or not). */
enum class Notify { No, Message, Mention }

/** How many messages a channel keeps in memory. */
const val KEEP = 300

/** Whether a mute (with its optional end time) is still on. */
fun muteActive(muted: Boolean, cfg: MuteConfig?, nowMs: Long): Boolean {
    if (!muted) return false
    // Fluxer sends the end as milliseconds (or an ISO time).
    val end = cfg?.endTime?.let { it.toLongOrNull() ?: parseTimeMs(it) } ?: return true
    return end > nowMs
}

private fun entries(v: JsonElement?): List<JsonElement> = v["entries"]?.arr() ?: v.arr()

class Store {
    /** What the personal notes channel is called (in the phone's language). */
    var notesTitle = "Personal notes"
    var me = User()
    var sessionId = ""
    val guilds = HashMap<Long, Guild>()
    val guildOrder = mutableListOf<Long>()
    val channels = HashMap<Long, Channel>()
    val private = mutableListOf<Long>()
    val users = HashMap<Long, User>()
    val members = HashMap<Pair<Long, Long>, Member>()
    val presences = HashMap<Long, Presence>()
    val readStates = HashMap<Long, ReadState>()
    val guildSettings = HashMap<Long?, UserGuildSettings>()
    var settings = UserSettings.Settings()
    val relationships = HashMap<Long, Relationship>()
    val messages = HashMap<Long, ChannelMessages>()

    /** Messages of ours that didn't go, by nonce, until they are sent again, deleted or did arrive. In memory only. */
    val unsent = mutableStateMapOf<String, Unsent>()
    val typing = HashMap<Long, MutableList<Pair<Long, Long>>>()
    val voice = HashMap<Long, MutableList<VoiceState>>()
    var memberList: MemberListState? = null
    val calls = HashMap<Long, CallState>()

    /** Your status from your other sessions (the one others see). */
    var status = "online"

    /** Your private notes about people (user → note). */
    val notes = HashMap<Long, String>()

    /** Direct messages pinned to the top of the chat list. */
    var pinnedDms: List<Long> = emptyList()

    /** The latest message of conversations whose messages aren't loaded (the chat list's previews). */
    val previews = HashMap<Long, Message>()

    /** Members asked for (op 8) and not answered yet. */
    val askedMembers = HashSet<Pair<Long, Long>>()
    var ready = false

    fun clear() {
        me = User(); sessionId = ""; guilds.clear(); guildOrder.clear(); channels.clear(); private.clear(); users.clear()
        members.clear(); presences.clear(); readStates.clear(); guildSettings.clear(); settings = UserSettings.Settings()
        relationships.clear(); messages.clear(); typing.clear(); voice.clear(); memberList = null; calls.clear(); unsent.clear()
        status = "online"; askedMembers.clear(); ready = false; notes.clear(); pinnedDms = emptyList(); previews.clear()
    }

    // ------------------------------------------------------------------ READY

    private fun addGuild(g: JsonElement): Long {
        val id = g.idOf("id") ?: 0
        val props = g["properties"] ?: g
        val guild = Guild(
            id = id,
            name = props["name"].str() ?: "",
            icon = props["icon"].str(),
            ownerId = props.idOf("owner_id"),
            defaultNotifications = (props["default_message_notifications"].long() ?: 0).toInt(),
            description = props["description"].str(),
            joinedAt = g["joined_at"].str(),
            memberCount = g["member_count"].long() ?: 0,
            large = g["large"].bool() ?: false,
            unavailable = g["unavailable"].bool() ?: false,
            roles = decode<List<Role>>(g["roles"]) ?: emptyList(),
            emojis = decode<List<Emoji>>(g["emojis"]) ?: emptyList(),
            stickers = decode<List<StickerItem>>(g["stickers"]) ?: emptyList(),
        )
        guilds[id]?.let { old -> if (guild.name.isEmpty()) guild.name = old.name }
        for (key in listOf("channels", "threads")) {
            for (c in g[key].arr()) {
                val ch = decode<Channel>(c)?.copy(guildId = id) ?: continue
                guild.channels += ch.id
                channels[ch.id] = ch
            }
        }
        for (m in g["members"].arr()) addMember(id, m)
        for (p in g["presences"].arr()) addPresence(p)
        for (v in g["voice_states"].arr()) decode<VoiceState>(v)?.let { voice.getOrPut(id) { mutableListOf() } += it }
        guilds[id] = guild
        if (id !in guildOrder) guildOrder += id
        return id
    }

    private fun addMember(guild: Long, m: JsonElement) {
        var mem = decode<Member>(m) ?: return
        mem.user?.let { u ->
            mem = mem.copy(user = null, userId = u.id)
            users[u.id] = u
        }
        val uid = mem.id()
        if (uid != 0L) {
            askedMembers.remove(guild to uid)
            members[guild to uid] = mem
        }
    }

    private fun addPresence(p: JsonElement) {
        val uid = p["user"].idOf("id") ?: p.idOf("user_id") ?: return
        val pr = decode<Presence>(p) ?: return
        p["user"]?.takeIf { it["username"] != null }?.let { decode<User>(it) }?.let { users[it.id] = it }
        presences[uid] = pr
    }

    private fun addPrivate(c: JsonElement) {
        var ch = decode<Channel>(c) ?: return
        val ids = ch.recipientIds.toMutableList()
        for (u in ch.recipients) {
            if (u.id !in ids) ids += u.id
            users[u.id] = u
        }
        ch = ch.copy(recipients = emptyList(), recipientIds = ids)
        if (ch.id !in private) private += ch.id
        channels[ch.id] = ch
    }

    fun ready(d: JsonElement) {
        // What isn't on the server yet is known only here: a new connection doesn't lose it.
        val before = me.id
        trimMessages(emptyList())
        val waiting = HashMap(messages)
        val kept = unsent.toMap()
        clear()
        me = decode<User>(d["user"]) ?: User()
        if (me.id == before) {
            messages.putAll(waiting)
            unsent.putAll(kept)
        }
        users[me.id] = me
        sessionId = d["session_id"].str() ?: ""
        for (u in d["users"].arr()) decode<User>(u)?.let { users[it.id] = it }
        val order = d["guilds"].arr().map { addGuild(it) }
        d["merged_members"].arr().forEachIndexed { i, list -> order.getOrNull(i)?.let { gid -> list.arr().forEach { addMember(gid, it) } } }
        for (c in d["private_channels"].arr()) addPrivate(c)
        for (rs in entries(d["read_states"] ?: d["read_state"])) decode<ReadState>(rs)?.let { if (it.readStateType == 0) readStates[it.id] = it }
        for (s in entries(d["user_guild_settings"])) guildSettingsOf(s)?.let { guildSettings[it.guildId] = it }
        settings = UserSettings.parse(d["user_settings"])
        (d["notes"] as? JsonObject)?.forEach { (k, v) -> k.toLongOrNull()?.let { notes[it] = v.str().orEmpty() } }
        pinnedDms = d["pinned_dms"].arr().mapNotNull { it.id() }
        for (r in d["relationships"].arr()) {
            var rel = decode<Relationship>(r) ?: continue
            rel.user?.let { u ->
                rel = rel.copy(user = null, userId = u.id)
                users[u.id] = u
            }
            relationships[rel.id] = rel
        }
        for (p in d["presences"].arr()) addPresence(p)
        d["merged_presences"]?.let { mergedPresences(it) }
        status = settings.status ?: "online"
        d["sessions"].arr().firstOrNull()?.get("status").str()?.takeIf { it.isNotEmpty() }?.let { status = it }
        ready = true
    }

    private fun mergedPresences(mp: JsonElement) {
        for (p in mp["friends"].arr()) addPresence(p)
        for (list in mp["guilds"].arr()) for (p in list.arr()) addPresence(p)
    }

    fun readySupplemental(d: JsonElement) {
        val order = d["guilds"].arr().mapNotNull { it.idOf("id") }
        d["guilds"].arr().forEachIndexed { i, g ->
            order.getOrNull(i)?.let { gid ->
                val list = g["voice_states"].arr().mapNotNull { decode<VoiceState>(it) }
                if (list.isNotEmpty()) voice[gid] = list.toMutableList()
            }
        }
        d["merged_members"].arr().forEachIndexed { i, list -> order.getOrNull(i)?.let { gid -> list.arr().forEach { addMember(gid, it) } } }
        d["merged_presences"]?.let { mergedPresences(it) }
        for (c in d["lazy_private_channels"].arr()) addPrivate(c)
    }

    // ------------------------------------------------------------------ events

    /** Applies a Gateway event; returns what changed. */
    fun apply(name: String, d: JsonElement, now: Long = Snowflake.nowMs()): List<Change> {
        when (name) {
            "READY" -> {
                ready(d)
                return listOf(Change.Everything)
            }
            "READY_SUPPLEMENTAL" -> {
                readySupplemental(d)
                return listOf(Change.Everything)
            }
            "MESSAGE_CREATE" -> return messageCreate(d)
            "MESSAGE_UPDATE" -> return messageUpdate(d)
            "MESSAGE_DELETE" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val m = d.idOf("id") ?: return emptyList()
                messages[c]?.list?.removeAll { it.id == m }
                return listOf(Change.Messages(c, MsgChange.Delete(m)))
            }
            "MESSAGE_DELETE_BULK" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val ids = d["ids"].arr().mapNotNull { it.id() }.toSet()
                messages[c]?.list?.removeAll { it.id in ids }
                return listOf(Change.Messages(c, MsgChange.Many))
            }
            "MESSAGE_REACTION_ADD", "MESSAGE_REACTION_REMOVE" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val m = d.idOf("message_id") ?: return emptyList()
                val u = d.idOf("user_id") ?: return emptyList()
                val emoji = decode<Emoji>(d["emoji"]) ?: Emoji()
                d["member"]?.let { mem -> d.idOf("guild_id")?.let { addMember(it, mem) } }
                react(c, m, emoji, if (name == "MESSAGE_REACTION_ADD") 1 else -1, u == me.id)
                return listOf(Change.Messages(c, MsgChange.Reactions(m)))
            }
            "MESSAGE_REACTION_ADD_MANY" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val m = d.idOf("message_id") ?: return emptyList()
                for (r in d["reactions"].arr()) {
                    val emoji = decode<Emoji>(r["emoji"]) ?: Emoji()
                    for (u in r["users"].arr().mapNotNull { it.id() }) react(c, m, emoji, 1, u == me.id)
                }
                return listOf(Change.Messages(c, MsgChange.Reactions(m)))
            }
            "MESSAGE_REACTION_REMOVE_ALL", "MESSAGE_REACTION_REMOVE_EMOJI" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val m = d.idOf("message_id") ?: return emptyList()
                val emoji = d["emoji"]?.let { decode<Emoji>(it) }
                updateMessage(c, m) { msg -> msg.copy(reactions = if (emoji != null) msg.reactions.filterNot { it.emoji.same(emoji) } else emptyList()) }
                return listOf(Change.Messages(c, MsgChange.Reactions(m)))
            }
            "MESSAGE_POLL_VOTE_ADD", "MESSAGE_POLL_VOTE_REMOVE" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val m = d.idOf("message_id") ?: return emptyList()
                val answer = (d["answer_id"].long() ?: 0).toInt()
                val mine = d.idOf("user_id") == me.id
                val add = name.endsWith("ADD")
                updateMessage(c, m) { msg ->
                    val poll = msg.poll ?: return@updateMessage msg
                    val res = poll.results ?: PollResults()
                    val counts = res.answerCounts.toMutableList()
                    val i = counts.indexOfFirst { it.id == answer }
                    if (i >= 0) {
                        val a = counts[i]
                        counts[i] = a.copy(count = if (add) a.count + 1 else maxOf(0, a.count - 1), meVoted = if (mine) add else a.meVoted)
                    } else if (add) {
                        counts += PollCount(answer, 1, mine)
                    }
                    msg.copy(poll = poll.copy(results = res.copy(answerCounts = counts)))
                }
                return listOf(Change.Messages(c, MsgChange.Edit(m)))
            }
            "MESSAGE_ACK" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val rs = readStates.getOrPut(c) { ReadState(id = c) }
                rs.lastMessageId = d.idOf("message_id")
                rs.mentionCount = (d["mention_count"].long() ?: 0).toInt()
                return listOf(Change.Unread(c))
            }
            "CHANNEL_PINS_ACK" -> return emptyList()
            "CHANNEL_CREATE", "CHANNEL_UPDATE", "THREAD_CREATE", "THREAD_UPDATE" -> {
                var ch = decode<Channel>(d) ?: return emptyList()
                if (ch.isPrivate()) {
                    addPrivate(d)
                    return listOf(Change.Private, Change.ChannelC(ch.id))
                }
                val gid = ch.guildId
                val id = ch.id
                gid?.let { guilds[it] }?.let { g -> if (id !in g.channels) g.channels += id }
                if (ch.lastMessageId == null) ch = ch.copy(lastMessageId = channels[id]?.lastMessageId)
                channels[id] = ch
                return listOf(Change.ChannelC(id), Change.GuildC(gid ?: 0))
            }
            "CHANNEL_DELETE", "THREAD_DELETE" -> {
                val id = d.idOf("id") ?: return emptyList()
                val gid = d.idOf("guild_id")
                channels.remove(id)
                forget(id)
                private.remove(id)
                gid?.let { guilds[it] }?.channels?.remove(id)
                return listOf(Change.ChannelC(id), Change.GuildC(gid ?: 0), Change.Private)
            }
            "THREAD_LIST_SYNC" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                for (t in d["threads"].arr()) {
                    val ch = decode<Channel>(t)?.copy(guildId = gid) ?: continue
                    guilds[gid]?.let { g -> if (ch.id !in g.channels) g.channels += ch.id }
                    channels[ch.id] = ch
                }
                return listOf(Change.GuildC(gid))
            }
            "CHANNEL_RECIPIENT_ADD", "CHANNEL_RECIPIENT_REMOVE" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val user = d["user"]?.let { decode<User>(it) }
                val ch = channels[c]
                if (user != null && ch != null) {
                    if (name.endsWith("ADD")) {
                        if (user.id !in ch.recipientIds) channels[c] = ch.copy(recipientIds = ch.recipientIds + user.id)
                        users[user.id] = user
                    } else {
                        channels[c] = ch.copy(recipientIds = ch.recipientIds - user.id)
                    }
                }
                return listOf(Change.ChannelC(c), Change.Private)
            }
            "GUILD_CREATE", "GUILD_SYNC" -> {
                val id = addGuild(d)
                return listOf(Change.Guilds, Change.GuildC(id))
            }
            "GUILD_UPDATE" -> {
                val id = d.idOf("id") ?: d.idOf("guild_id") ?: return emptyList()
                guilds[id]?.let { g ->
                    d["name"].str()?.let { g.name = it }
                    if (d is JsonObject && d.containsKey("icon")) g.icon = d["icon"].str()
                    d["roles"]?.let { decode<List<Role>>(it) }?.let { g.roles = it }
                    d["default_message_notifications"].long()?.let { g.defaultNotifications = it.toInt() }
                    g.ownerId = d.idOf("owner_id") ?: g.ownerId
                }
                return listOf(Change.Guilds, Change.GuildC(id))
            }
            "GUILD_DELETE" -> {
                val id = d.idOf("id") ?: return emptyList()
                if (d["unavailable"].bool() == true) {
                    guilds[id]?.unavailable = true
                } else {
                    guilds.remove(id)?.let { g ->
                        for (c in g.channels) {
                            channels.remove(c)
                            forget(c)
                        }
                        guildOrder.remove(id)
                    }
                }
                return listOf(Change.Guilds)
            }
            "GUILD_ROLE_CREATE", "GUILD_ROLE_UPDATE" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                val role = d["role"]?.let { decode<Role>(it) }
                val g = guilds[gid]
                if (role != null && g != null) g.roles = g.roles.filter { it.id != role.id } + role
                return listOf(Change.GuildC(gid), Change.Members(gid))
            }
            "GUILD_ROLE_DELETE" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                val rid = d.idOf("role_id") ?: return emptyList()
                guilds[gid]?.let { g -> g.roles = g.roles.filter { it.id != rid } }
                return listOf(Change.GuildC(gid))
            }
            "GUILD_EMOJIS_UPDATE" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                val e = d["emojis"]?.let { decode<List<Emoji>>(it) }
                if (e != null) guilds[gid]?.emojis = e
                return listOf(Change.GuildC(gid))
            }
            "GUILD_STICKERS_UPDATE" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                val s = d["stickers"]?.let { decode<List<StickerItem>>(it) }
                if (s != null) guilds[gid]?.stickers = s
                return listOf(Change.GuildC(gid))
            }
            "GUILD_MEMBER_UPDATE", "GUILD_MEMBER_ADD" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                addMember(gid, d)
                val mine = d["user"].idOf("id") == me.id
                return if (mine) listOf(Change.Members(gid), Change.GuildC(gid)) else listOf(Change.Members(gid))
            }
            "GUILD_MEMBERS_CHUNK" -> {
                val gid = d.idOf("guild_id") ?: return emptyList()
                for (m in d["members"].arr()) addMember(gid, m)
                for (p in d["presences"].arr()) addPresence(p)
                for (nf in d["not_found"].arr().mapNotNull { it.id() }) askedMembers.remove(gid to nf)
                return listOf(Change.Members(gid))
            }
            "GUILD_MEMBER_LIST_UPDATE" -> return memberListUpdate(d)
            "PRESENCE_UPDATE" -> {
                val uid = d["user"].idOf("id")
                addPresence(d)
                return if (uid != null) listOf(Change.PresenceC(uid)) else emptyList()
            }
            "TYPING_START" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                val u = d.idOf("user_id") ?: return emptyList()
                val g = d.idOf("guild_id")
                val m = d["member"]
                if (g != null && m != null) addMember(g, m)
                if (u == me.id) return emptyList()
                val list = typing.getOrPut(c) { mutableListOf() }
                list.removeAll { (x, until) -> x == u || until <= now }
                list += u to now + 10_000
                return listOf(Change.Typing(c))
            }
            "USER_GUILD_SETTINGS_UPDATE" -> {
                guildSettingsOf(d)?.let { gs -> if ((guildSettings[gs.guildId]?.version ?: 0) <= gs.version) guildSettings[gs.guildId] = gs }
                return listOf(Change.Settings, Change.Guilds)
            }
            "USER_SETTINGS_UPDATE" -> {
                settings = UserSettings.parse(d, settings)
                d["status"].str()?.let { status = it }
                return listOf(Change.Settings, Change.Guilds)
            }
            "USER_NOTE_UPDATE" -> {
                d.idOf("id")?.let { notes[it] = d["note"].str().orEmpty() }
                return listOf(Change.Settings)
            }
            "USER_PINNED_DMS_UPDATE" -> {
                pinnedDms = (d["pinned_dms"] ?: d).arr().mapNotNull { it.id() }
                return listOf(Change.Private)
            }
            "SESSIONS_REPLACE" -> {
                d.arr().firstOrNull()?.get("status").str()?.takeIf { it.isNotEmpty() }?.let { status = it }
                return listOf(Change.Settings)
            }
            "USER_UPDATE" -> {
                val u = decode<User>(d) ?: return emptyList()
                if (u.id == me.id) me = u
                users[u.id] = u
                return listOf(Change.UserC(u.id), Change.Settings)
            }
            "RELATIONSHIP_ADD", "RELATIONSHIP_UPDATE" -> {
                var rel = decode<Relationship>(d)
                if (rel != null) {
                    rel.user?.let { u ->
                        rel = rel!!.copy(user = null, userId = u.id)
                        users[u.id] = u
                    }
                    relationships[rel!!.id] = rel!!
                }
                return listOf(Change.Relationships)
            }
            "RELATIONSHIP_REMOVE" -> {
                d.idOf("id")?.let { relationships.remove(it) }
                return listOf(Change.Relationships)
            }
            "PASSIVE_UPDATES" -> {
                // Fluxer: the last message of channels in communities that aren't active, and their voice states.
                val out = mutableListOf<Change>()
                (d["channels"] as? JsonObject)?.forEach { (k, v) ->
                    val id = k.toLongOrNull() ?: return@forEach
                    channels[id]?.let { ch -> channels[id] = ch.copy(lastMessageId = v.id() ?: ch.lastMessageId) }
                    out += Change.Unread(id)
                }
                for (v in d["voice_states"].arr()) putVoice(v)
                out += Change.Voice(d.idOf("guild_id"))
                return out
            }
            "PASSIVE_UPDATE_V2", "PASSIVE_UPDATE_V1", "CHANNEL_UNREAD_UPDATE" -> {
                val out = mutableListOf<Change>()
                val key = when (name) {
                    "PASSIVE_UPDATE_V2" -> "updated_channels"
                    "PASSIVE_UPDATE_V1" -> "channels"
                    else -> "channel_unread_updates"
                }
                for (c in d[key].arr()) {
                    val id = c.idOf("id") ?: continue
                    val ch = channels[id] ?: continue
                    channels[id] = ch.copy(
                        lastMessageId = c.idOf("last_message_id") ?: ch.lastMessageId,
                        lastPinTimestamp = c["last_pin_timestamp"].str() ?: ch.lastPinTimestamp,
                    )
                    out += Change.Unread(id)
                }
                d.idOf("guild_id")?.let { gid ->
                    val vs = voice.getOrPut(gid) { mutableListOf() }
                    val removed = d["removed_voice_states"].arr().mapNotNull { it.id() }
                    vs.removeAll { it.userId in removed }
                    for (v in d["updated_voice_states"].arr() + d["voice_states"].arr()) {
                        val st = decode<VoiceState>(v) ?: continue
                        vs.removeAll { it.userId == st.userId }
                        if (st.channelId != null) vs += st
                    }
                    for (m in d["updated_members"].arr() + d["members"].arr()) addMember(gid, m)
                    out += Change.Voice(gid)
                }
                return out
            }
            "VOICE_STATE_UPDATE" -> {
                val v = putVoice(d) ?: return emptyList()
                return listOf(Change.Voice(v.guildId))
            }
            "CALL_CREATE", "CALL_UPDATE" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                calls[c] = CallState(c, d["ringing"].arr().mapNotNull { it.id() }, d.idOf("message_id"))
                for (v in d["voice_states"].arr()) putVoice(v)
                return listOf(Change.Call(c), Change.Voice(null))
            }
            "CALL_DELETE" -> {
                val c = d.idOf("channel_id") ?: return emptyList()
                calls.remove(c)
                if (d["unavailable"].bool() != true) voice[0]?.removeAll { it.channelId == c }
                return listOf(Change.Call(c), Change.Voice(null))
            }
            else -> return emptyList()
        }
    }

    /** A voice state: this connection leaves wherever it was and joins its channel (none: it left). */
    private fun putVoice(d: JsonElement): VoiceState? {
        val v = decode<VoiceState>(d) ?: return null
        val g = v.guildId
        val m = d["member"]
        if (g != null && m != null) addMember(g, m)
        for (list in voice.values) list.removeAll { it.userId == v.userId && (it.connectionId == v.connectionId || v.connectionId == null) }
        if (v.channelId != null) voice.getOrPut(g ?: 0) { mutableListOf() } += v
        return v
    }

    /** Notification settings; Fluxer sends channel overrides as a map by channel id. */
    fun guildSettingsOf(d: JsonElement): UserGuildSettings? {
        val o = d as? JsonObject ?: return null
        val ov = o["channel_overrides"]
        val norm = if (ov is JsonObject) JsonObject(o + ("channel_overrides" to toJson(ov.map { (k, v) -> JsonObject((v as? JsonObject ?: JsonObject(emptyMap())) + ("channel_id" to JsonPrimitive(k))) }))) else o
        return decode<UserGuildSettings>(norm)
    }

    private inline fun updateMessage(c: Long, m: Long, f: (Message) -> Message) {
        val list = messages[c]?.list ?: return
        val i = list.indexOfFirst { it.id == m }
        if (i >= 0) list[i] = f(list[i])
    }

    private fun react(c: Long, m: Long, emoji: Emoji, delta: Int, mine: Boolean) {
        updateMessage(c, m) { msg ->
            val rs = msg.reactions.toMutableList()
            val i = rs.indexOfFirst { it.emoji.same(emoji) }
            if (i >= 0) {
                val r = rs[i]
                val n = r.copy(
                    count = maxOf(0, r.count + delta),
                    countDetails = r.countDetails.copy(normal = maxOf(0, r.countDetails.normal + delta)),
                    me = if (mine) delta > 0 else r.me,
                )
                if (n.count == 0) rs.removeAt(i) else rs[i] = n
            } else if (delta > 0) {
                rs += Reaction(1, ReactionCounts(0, 1), mine, false, emoji)
            }
            msg.copy(reactions = rs)
        }
    }

    private fun messageCreate(d: JsonElement): List<Change> {
        var m = Message.parse(d) ?: return emptyList()
        val c = m.channelId
        val gid = m.guildId ?: channels[c]?.guildId
        if (m.guildId != gid) m = m.copy(guildId = gid)
        val mem = d["member"]
        if (gid != null && mem is JsonObject) addMember(gid, JsonObject(mem + ("user" to (d["author"] ?: JsonNull))))
        if (m.author.id != 0L && m.author.username.isNotEmpty() && m.webhookId == null) users[m.author.id] = m.author
        for (u in m.mentions) users[u.id] = u
        val changes = mutableListOf<Change>()
        val ch = channels[c]
        if (ch != null) {
            channels[c] = ch.copy(lastMessageId = m.id)
            if (ch.isPrivate()) {
                // The DM moves to the top of the list.
                private.remove(c)
                private.add(0, c)
                changes += Change.Private
            }
        } else if (gid == null) {
            // A DM that wasn't known (someone wrote first): its details come with CHANNEL_CREATE.
            changes += Change.Private
        }
        if (m.author.id == me.id) {
            val rs = readStates.getOrPut(c) { ReadState(id = c) }
            rs.lastMessageId = m.id
            rs.mentionCount = 0
        } else if (!blocked(m.author.id) && countsAsMention(m)) {
            readStates.getOrPut(c) { ReadState(id = c) }.mentionCount += 1
        }
        typing[c]?.removeAll { it.first == m.author.id }
        previews[c] = m
        val id = m.id
        var known = false
        messages[c]?.let { cm ->
            // Our own message comes back with the nonce: it replaces the one being sent.
            if (m.nonceStr()?.let { removePending(c, it) } == true && !cm.atLatest) changes += Change.Messages(c, MsgChange.Many)
            if (cm.atLatest) {
                if (cm.list.none { it.id == id }) {
                    cm.list.add(m)
                    cm.list.sortBy { if (it.id == 0L) Long.MAX_VALUE else it.id }
                    if (cm.list.size > KEEP) {
                        val drop = cm.list.size - KEEP
                        repeat(drop) { cm.list.removeAt(0) }
                        cm.moreBefore = true
                    }
                }
                known = true
            }
        }
        changes += Change.Unread(c)
        if (known) changes += Change.Messages(c, MsgChange.New(id))
        changes += Change.Typing(c)
        return changes
    }

    private fun messageUpdate(d: JsonElement): List<Change> {
        val c = d.idOf("channel_id") ?: return emptyList()
        val id = d.idOf("id") ?: return emptyList()
        val list = messages[c]?.list ?: return emptyList()
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return emptyList()
        // Updates can be partial: lay the new fields over the old message.
        val merged = list[i].toJson().merged(d as? JsonObject ?: return emptyList())
        Message.parse(merged)?.let { list[i] = it }
        return listOf(Change.Messages(c, MsgChange.Edit(id)))
    }

    private fun memberListUpdate(d: JsonElement): List<Change> {
        val gid = d.idOf("guild_id") ?: return emptyList()
        val listId = d["id"].str() ?: ""
        val cur = memberList
        val list = if (cur != null && cur.guild == gid && cur.id == listId) cur else MemberListState(gid, listId).also { memberList = it }
        val found = mutableListOf<JsonElement>()
        list.memberCount = (d["member_count"].long() ?: list.memberCount.toLong()).toInt()
        list.onlineCount = (d["online_count"].long() ?: list.onlineCount.toLong()).toInt()
        fun itemOf(it: JsonElement?): ListItem? {
            it["group"]?.let { g -> return ListItem.Group(g["id"].str() ?: "", (g["count"].long() ?: 0).toInt()) }
            val m = it["member"] ?: return null
            val uid = m["user"].idOf("id") ?: return null
            found += m
            return ListItem.MemberItem(uid)
        }
        fun ensure(n: Int) {
            while (list.items.size < n) list.items += null
        }
        for (op in d["ops"].arr()) {
            when (op["op"].str()) {
                "SYNC" -> {
                    val r = op["range"].arr()
                    val start = (r.getOrNull(0).long() ?: 0).toInt()
                    val end = (r.getOrNull(1).long() ?: 0).toInt()
                    ensure(end + 1)
                    for (k in start..end) list.items[k] = null
                    op["items"].arr().forEachIndexed { k, it ->
                        val x = itemOf(it)
                        ensure(start + k + 1)
                        list.items[start + k] = x
                    }
                }
                "INSERT" -> {
                    val idx = (op["index"].long() ?: 0).toInt()
                    val x = itemOf(op["item"])
                    ensure(idx)
                    list.items.add(idx, x)
                }
                "UPDATE" -> {
                    val idx = (op["index"].long() ?: 0).toInt()
                    val x = itemOf(op["item"])
                    ensure(idx + 1)
                    list.items[idx] = x
                }
                "DELETE" -> {
                    val idx = (op["index"].long() ?: 0).toInt()
                    if (idx < list.items.size) list.items.removeAt(idx)
                }
                "INVALIDATE" -> {
                    val r = op["range"].arr()
                    val start = (r.getOrNull(0).long() ?: 0).toInt()
                    val end = (r.getOrNull(1).long() ?: 0).toInt()
                    for (k in start..minOf(end, list.items.size - 1)) if (k < list.items.size) list.items[k] = null
                }
            }
        }
        // The group headers carry their counts too.
        for (g in d["groups"].arr()) {
            val gs = g["id"].str() ?: ""
            val count = (g["count"].long() ?: 0).toInt()
            for (k in list.items.indices) {
                val it = list.items[k]
                if (it is ListItem.Group && it.id == gs) list.items[k] = it.copy(count = count)
            }
        }
        for (m in found) {
            addMember(gid, m)
            val p = m["presence"]
            if (p is JsonObject) addPresence(if (p["user"] == null) JsonObject(p + ("user" to (m["user"] ?: JsonNull))) else p)
        }
        return listOf(Change.MemberList(gid), Change.Members(gid))
    }

    // ------------------------------------------------------------------ messages

    /** Puts fetched messages into the channel's list. [latest]: these are the newest ones. */
    fun addMessages(channel: Long, fetched: List<Message>, latest: Boolean, older: Boolean, requested: Int) {
        val gid = channels[channel]?.guildId
        val list = fetched.map { m ->
            val mm = if (m.guildId == null && gid != null) m.copy(guildId = gid).also { it.raw = m.raw } else m
            if (mm.author.id != 0L && mm.webhookId == null) users.getOrPut(mm.author.id) { mm.author }
            if (gid != null && mm.member != null) members[gid to mm.author.id] = mm.member.copy(userId = mm.author.id)
            mm
        }.toMutableList()
        val full = list.size >= requested
        val cm = messages.getOrPut(channel) { ChannelMessages() }
        val waiting = stillWaiting(cm.list.filter { it.id == 0L }, list)
        if (older) {
            cm.moreBefore = full
            list.addAll(cm.list.filter { it.id != 0L })
            cm.list = (list.sortedBy { it.id }.distinctBy { it.id } + waiting).toMutableList()
        } else {
            cm.list = (list.sortedBy { it.id } + waiting).toMutableList()
            cm.moreBefore = full
            cm.atLatest = latest
        }
    }

    /**
     * Those of [pending] that aren't among [fetched] yet; the others did arrive. The history doesn't always carry the nonce:
     * then it is a message of ours with the same text, made after we sent it (the clocks may differ a minute). Not one that is
     * known not to have been sent: the same text there was written anew.
     */
    private fun stillWaiting(pending: List<Message>, fetched: List<Message>): List<Message> {
        val mine = fetched.filter { it.author.id == me.id }.sortedBy { it.id }.toMutableList()
        return pending.filter { p ->
            val sentAt = Snowflake.timeMs(p.nonceStr()?.toLongOrNull() ?: return@filter true)
            val it = mine.firstOrNull { it.nonceStr() == p.nonceStr() }
                ?: mine.takeIf { p.content.isNotBlank() && mayHaveArrived(p) }?.firstOrNull { it.nonceStr() == null && it.content.trim() == p.content.trim() && it.timeMs() >= sentAt - 60_000 }
            val waits = it == null || !mine.remove(it)
            if (!waits) unsent.remove(p.nonceStr())
            waits
        }
    }

    private fun mayHaveArrived(p: Message): Boolean = unsent[p.nonceStr()]?.error.let { it == null || it is ApiError.NoAnswer }

    /** A message being sent, shown before the server confirms it (its ID is 0 until then). */
    fun addPending(m: Message) {
        messages.getOrPut(m.channelId) { ChannelMessages() }.list.add(m)
    }

    /** Takes it away (it arrived, is deleted, or is sent again); false when it wasn't there. */
    fun removePending(channel: Long, nonce: String): Boolean {
        unsent.remove(nonce)
        return messages[channel]?.list?.removeAll { it.id == 0L && it.nonceStr() == nonce } == true
    }

    /** The message [addPending] shows didn't go: kept whole. False when it isn't there any more (it did arrive). */
    fun keepUnsent(channel: Long, nonce: String, m: Unsent): Boolean {
        val there = messages[channel]?.list?.any { it.id == 0L && it.nonceStr() == nonce } == true
        if (there) unsent[nonce] = m
        return there
    }

    /** The channel is gone, and with it what couldn't be sent there. */
    private fun forget(channel: Long) {
        messages.remove(channel)?.list?.forEach { if (it.id == 0L) unsent.remove(it.nonceStr()) }
    }

    fun message(channel: Long, id: Long): Message? = messages[channel]?.list?.firstOrNull { it.id == id }

    /** Forgets the messages of channels not on screen (going to the background), but not ours that aren't on the server yet. */
    fun trimMessages(keep: Collection<Long>) {
        val all = messages.entries.iterator()
        while (all.hasNext()) {
            val (channel, cm) = all.next()
            if (channel in keep) continue
            cm.list.removeAll { it.id != 0L }
            cm.atLatest = false
            if (cm.list.isEmpty()) all.remove()
        }
    }

    // ------------------------------------------------------------------ names and looks

    fun user(id: Long): User? = users[id]
    fun member(guild: Long, user: Long): Member? = members[guild to user]

    /** The name shown for [user] in [guild]: the server nickname, the display name, the username. */
    fun displayName(guild: Long?, user: Long): String {
        guild?.let { member(it, user) }?.nick?.takeIf { it.isNotEmpty() }?.let { return it }
        relationships[user]?.nickname?.takeIf { it.isNotEmpty() }?.let { return it }
        return user(user)?.displayName() ?: "?"
    }

    /** The colour of a member's highest coloured role (0: none). */
    fun memberColour(guild: Long, user: Long): Long {
        val m = member(guild, user) ?: return 0
        val g = guilds[guild] ?: return 0
        return g.roles.filter { it.id in m.roles && it.colour() != 0L }.maxByOrNull { it.position }?.colour() ?: 0
    }

    /** A member's roles, highest first. */
    fun memberRoles(guild: Long, user: Long): List<Role> {
        val m = member(guild, user) ?: return emptyList()
        val g = guilds[guild] ?: return emptyList()
        return g.roles.filter { it.id in m.roles }.sortedByDescending { it.position }
    }

    fun role(guild: Long?, id: Long): Role? =
        if (guild != null) guilds[guild]?.roles?.firstOrNull { it.id == id } else guilds.values.asSequence().flatMap { it.roles }.firstOrNull { it.id == id }

    fun emoji(id: Long): Pair<Guild, Emoji>? {
        for (g in guilds.values) g.emojis.firstOrNull { it.id == id }?.let { return g to it }
        return null
    }

    /** A channel's name for people: #name, the DM partner, or the group's name or members. */
    fun channelName(id: Long): String {
        val c = channels[id] ?: return "?"
        if (c.kind == ChannelType.NOTES) return notesTitle
        c.name?.takeIf { it.isNotEmpty() }?.let { return it }
        if (c.isPrivate()) {
            val names = c.recipientIds.map { displayName(null, it) }
            if (names.isNotEmpty()) return names.joinToString(", ")
        }
        return "?"
    }

    fun presence(user: Long): Presence? = presences[user]

    /** "online", "idle", "dnd" or "offline". */
    fun statusOf(user: Long): String {
        if (user == me.id) return status
        return presences[user]?.status?.takeIf { it.isNotEmpty() } ?: "offline"
    }

    fun blocked(user: Long): Boolean = relationships[user]?.kind == 2

    fun friends(): List<Long> = relationships.values.filter { it.kind == 1 }.map { it.id }.sortedBy { displayName(null, it).lowercase() }

    // ------------------------------------------------------------------ permissions

    private fun myRoles(guild: Long): List<Long> = member(guild, me.id)?.roles ?: emptyList()

    /** Your permissions in a channel (everything in DMs). */
    fun perms(channel: Long, now: Long = Snowflake.nowMs()): Long {
        val c = channels[channel] ?: return 0
        val gid = c.guildId ?: return Perms.ALL
        val g = guilds[gid] ?: return 0
        // Threads follow their parent channel.
        val baseCh = if (c.isThread()) c.parentId?.let { channels[it] } ?: c else c
        val roles = myRoles(gid)
        val base = Perms.base(gid, g.ownerId, me.id, roles, g.roles)
        var p = Perms.channel(base, gid, me.id, roles, baseCh.permissionOverwrites)
        val until = parseTimeMs(member(gid, me.id)?.communicationDisabledUntil)
        if (until != null && until > now) p = Perms.timedOut(p)
        return p
    }

    fun can(channel: Long, perm: Long): Boolean = perms(channel) and perm == perm

    /** Whether you can write in [channel] (threads need their own permission; locked ones only for moderators). */
    fun canSend(channel: Long): Boolean {
        val c = channels[channel] ?: return false
        if (c.isPrivate()) return true
        val p = perms(channel)
        return if (c.isThread()) {
            val locked = c.threadMetadata?.locked == true
            p and Perms.SEND_MESSAGES_IN_THREADS != 0L && (!locked || p and Perms.MANAGE_MESSAGES != 0L)
        } else {
            p and Perms.SEND_MESSAGES != 0L
        }
    }

    // ------------------------------------------------------------------ server and channel lists

    /** The community list as Fluxer shows it: in your folders' order, new servers (not in any folder yet) on top. */
    fun guildList(): List<GuildEntry> {
        val out = mutableListOf<GuildEntry>()
        val placed = settings.folders.flatMap { it.guildIds }.toSet()
        // Servers not in the settings yet (just joined) come first, newest first.
        val loose = guildOrder.filter { it !in placed }.sortedByDescending { parseTimeMs(guilds[it]?.joinedAt) ?: 0 }
        loose.forEach { out += GuildEntry.G(it) }
        for (f in settings.folders) {
            val gs = f.guildIds.filter { guilds.containsKey(it) }
            if (gs.isEmpty()) continue
            if (f.id != null && (gs.size > 1 || f.name != null)) out += GuildEntry.Folder(f.id, f.name, f.color, gs)
            else gs.forEach { out += GuildEntry.G(it) }
        }
        return out
    }

    /** DMs and group DMs, most recent first. */
    fun privateList(): List<Long> = private.filter { channels.containsKey(it) }
        .sortedWith(compareBy<Long>({ it !in pinnedDms }, { -(channels[it]?.lastMessageId ?: it) }))

    /**
     * A server's channel list: channels without a category first, then each category; text-like channels before
     * voice ones, by position. Channels you can't see are left out, and so are empty categories.
     */
    fun sections(guild: Long): List<Section> {
        val g = guilds[guild] ?: return emptyList()
        val visible = g.channels.mapNotNull { channels[it] }.filter { !it.isThread() && it.kind != ChannelType.STAGE && perms(it.id) and Perms.VIEW_CHANNEL != 0L }
        val order = compareBy<Channel>({ it.isVoice() }, { it.position }, { it.id })
        val out = mutableListOf<Section>()
        val top = visible.filter { it.kind != ChannelType.CATEGORY && it.parentId == null }.sortedWith(order)
        if (top.isNotEmpty()) out += Section(null, top)
        val cats = g.channels.mapNotNull { channels[it] }.filter { it.kind == ChannelType.CATEGORY }.sortedWith(compareBy({ it.position }, { it.id }))
        for (cat in cats) {
            val ch = visible.filter { it.parentId == cat.id && it.kind != ChannelType.CATEGORY }.sortedWith(order)
            if (ch.isNotEmpty()) out += Section(cat, ch)
        }
        return out
    }

    /** Active threads under a channel that are known, newest first. */
    fun threadsOf(parent: Long): List<Channel> =
        channels.values.filter { it.isThread() && it.parentId == parent && it.threadMetadata?.archived != true }.sortedByDescending { it.lastMessageId ?: it.id }

    /** Who's in a voice channel. */
    fun voiceMembers(channel: Long): List<VoiceState> {
        val key = channels[channel]?.guildId ?: 0
        return voice[key]?.filter { it.channelId == channel } ?: emptyList()
    }

    // ------------------------------------------------------------------ unread and notifications

    private fun settingsFor(guild: Long?): UserGuildSettings? = guildSettings[guild]
    private fun overrideFor(guild: Long?, channel: Long): ChannelOverride? = settingsFor(guild)?.channelOverrides?.firstOrNull { it.channelId == channel }

    fun guildMuted(guild: Long, now: Long = Snowflake.nowMs()): Boolean = settingsFor(guild)?.let { muteActive(it.muted, it.muteConfig, now) } == true

    private fun chain(c: Channel, id: Long): List<Long> {
        val out = mutableListOf(id)
        c.parentId?.let { p ->
            out += p
            channels[p]?.parentId?.let { out += it }
        }
        return out
    }

    /** The channel itself (or its category, or for threads its parent) is muted. */
    fun channelMuted(channel: Long, now: Long = Snowflake.nowMs()): Boolean {
        val c = channels[channel] ?: return false
        return chain(c, channel).any { id -> overrideFor(c.guildId, id)?.let { muteActive(it.muted, it.muteConfig, now) } == true }
    }

    /** Muted by itself, its category or its server. */
    fun muted(channel: Long): Boolean = channelMuted(channel) || channels[channel]?.guildId?.let { guildMuted(it) } == true

    /** The notification level in effect: 0 all messages, 1 only mentions, 2 nothing. */
    fun notifyLevel(channel: Long): Int {
        val c = channels[channel] ?: return 1
        val gid = c.guildId ?: return 0
        for (id in chain(c, channel)) {
            val o = overrideFor(gid, id)
            if (o != null && o.messageNotifications != 3) return o.messageNotifications
        }
        settingsFor(gid)?.let { if (it.messageNotifications != 3) return it.messageNotifications }
        return minOf(guilds[gid]?.defaultNotifications ?: 1, 1)
    }

    /** The message mentions you: directly, by a role you have, or @everyone/@here (unless suppressed). */
    fun mentionsMe(m: Message): Boolean {
        if (m.mentionsUser(me.id)) return true
        val gid = m.guildId ?: channels[m.channelId]?.guildId
        val s = settingsFor(gid)
        if ((m.mentionEveryone || m.mentionHere) && s?.suppressEveryone != true) return true
        if (gid != null && s?.suppressRoles != true) {
            val mine = myRoles(gid)
            if (m.mentionRoles.any { it in mine }) return true
        }
        return false
    }

    /** Whether a new message adds to the channel's mention count (the read state rules). */
    private fun countsAsMention(m: Message): Boolean {
        val private = channels[m.channelId]?.isPrivate() == true || (m.guildId == null && !channels.containsKey(m.channelId))
        if (private) return m.kind != 2 && (!channelMuted(m.channelId) || m.mentionsUser(me.id))
        return mentionsMe(m)
    }

    /** Whether a new message should notify, by your notification settings on the server (as FluxCtrl for Linux decides). */
    fun shouldNotify(m: Message, now: Long = Snowflake.nowMs()): Notify {
        if (m.author.id == me.id || blocked(m.author.id)) return Notify.No
        val mention = mentionsMe(m)
        if (m.flags and MessageFlags.SUPPRESS_NOTIFICATIONS != 0L && !mention) return Notify.No
        // System messages don't notify, except "started a call".
        if (!m.isRegular() && m.kind != 3) return Notify.No
        val ch = channels[m.channelId]
        val private = ch?.isPrivate() == true || (m.guildId == null && ch == null)
        if (private) {
            if (channelMuted(m.channelId, now) || settingsFor(null)?.let { muteActive(it.muted, it.muteConfig, now) } == true) return Notify.No
            return if (mention) Notify.Mention else Notify.Message
        }
        val gid = m.guildId ?: ch?.guildId
        if (gid != null && guildMuted(gid, now) || channelMuted(m.channelId, now)) return Notify.No
        return when (notifyLevel(m.channelId)) {
            0 -> if (mention) Notify.Mention else Notify.Message
            1 -> if (mention) Notify.Mention else Notify.No
            else -> Notify.No
        }
    }

    /** The channel has messages you haven't read. */
    fun unread(channel: Long): Boolean {
        val c = channels[channel] ?: return false
        val last = c.lastMessageId ?: return false
        val rs = readStates[channel]
        if (rs != null) return rs.lastMessageId?.let { last > it } ?: true
        // Never opened: unread only for direct messages (a community's old channels aren't news), as on Linux.
        return c.isPrivate()
    }

    fun mentionCount(channel: Long): Int = readStates[channel]?.mentionCount ?: 0

    /** The last message you've read in a channel. */
    fun lastRead(channel: Long): Long? = readStates[channel]?.lastMessageId

    /** A server's unread state: (unread, mentions). Muted channels don't count as unread; their mentions still do. */
    fun guildUnread(guild: Long): Pair<Boolean, Int> {
        val g = guilds[guild] ?: return false to 0
        val gmuted = guildMuted(guild)
        var unread = false
        var mentions = 0
        for (id in g.channels) {
            val ch = channels[id] ?: continue
            if (!ch.hasMessages() || ch.isVoice()) continue
            if (perms(id) and Perms.VIEW_CHANNEL == 0L) continue
            mentions += mentionCount(id)
            if (!gmuted && !channelMuted(id) && unread(id) && notifyLevel(id) != 2) unread = true
        }
        return unread to mentions
    }

    /** Unread DMs and their mentions (every unread message in a DM counts). */
    fun privateUnread(): Int = private.filter { !channelMuted(it) }.sumOf { mentionCount(it) }

    /** Read-state flags for an ack (guild channel, thread). */
    fun ackFlags(channel: Long): Long {
        val c = channels[channel] ?: return 0
        var f = 0L
        if (c.guildId != null) f = f or 1
        if (c.isThread()) f = f or 2
        return f
    }

    /** Marks a channel read here (the server confirms with MESSAGE_ACK); the message to ack, or null when nothing to do. */
    fun markRead(channel: Long): Long? {
        val last = channels[channel]?.lastMessageId ?: return null
        val rs = readStates.getOrPut(channel) { ReadState(id = channel) }
        if (rs.lastMessageId == last && rs.mentionCount == 0) return null
        rs.lastMessageId = last
        rs.mentionCount = 0
        return last
    }

    /** Who's typing in a channel now. */
    fun typingIn(channel: Long, now: Long = Snowflake.nowMs()): List<Long> = typing[channel]?.filter { it.second > now }?.map { it.first } ?: emptyList()

    /** Members whose names start with (then contain) [q] (for mention suggestions), from what's known. */
    fun findMembers(guild: Long?, channel: Long, q: String, max: Int): List<Long> {
        val ql = q.lowercase()
        val ids = (if (guild != null) members.keys.filter { it.first == guild }.map { it.second } else channels[channel]?.recipientIds ?: emptyList()).toMutableList()
        // People who wrote recently first.
        messages[channel]?.list?.asReversed()?.forEach { if (it.author.id !in ids) ids += it.author.id }
        data class Hit(val rank: Int, val name: String, val id: Long)
        val hits = ids.filter { it != 0L }.mapNotNull { u ->
            val name = displayName(guild, u).lowercase()
            val uname = user(u)?.username?.lowercase() ?: ""
            val rank = when {
                name.startsWith(ql) || uname.startsWith(ql) -> 0
                name.contains(ql) || uname.contains(ql) -> 1
                else -> return@mapNotNull null
            }
            Hit(rank, name, u)
        }.sortedWith(compareBy({ it.rank }, { it.name }, { it.id })).distinctBy { it.id }
        return hits.take(max).map { it.id }
    }

    /** Custom emoji you can use here: this server's (FluxCtrl can't tell Nitro). Sorted by name. */
    fun usableEmoji(guild: Long?): List<Pair<Long, Emoji>> {
        val g = guild?.let { guilds[it] } ?: return emptyList()
        val mine = myRoles(g.id)
        return g.emojis.filter { e -> e.available != false && (e.roles.isEmpty() || e.roles.any { it in mine }) }
            .map { g.id to it }.sortedBy { it.second.name.orEmpty().lowercase() }
    }

    /** Every server's emoji, grouped by server, for the reaction picker. */
    fun allEmoji(): List<Triple<Long, String, List<Emoji>>> {
        val out = mutableListOf<Triple<Long, String, List<Emoji>>>()
        for (e in guildList()) {
            val ids = when (e) {
                is GuildEntry.G -> listOf(e.id)
                is GuildEntry.Folder -> e.guilds
            }
            for (g in ids) {
                val guild = guilds[g] ?: continue
                val list = guild.emojis.filter { it.available != false }
                if (list.isNotEmpty()) out += Triple(g, guild.name, list)
            }
        }
        return out
    }

    /** Mention names in one server (or in DMs). */
    fun names(guild: Long?): Names = object : Names {
        override fun user(id: Long) = displayName(guild, id)
        override fun role(id: Long) = role(guild, id)?.name ?: "role"
        override fun channel(id: Long) = channelName(id)
    }
}

/** A JSON value's text for building payloads. */
internal fun JsonElement?.asPrimitiveText(): String? = (this as? JsonPrimitive)?.content
