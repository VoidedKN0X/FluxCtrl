package com.vknxworks.fluxctrl.data.flux

/**
 * Permissions, worked out as Fluxer (and FluxCtrl for Linux) does: the server owner and administrators may do everything; otherwise
 * @everyone's and your roles' permissions, then the channel's overwrites for @everyone, your roles (together) and
 * you. Channels you can't see are hidden, and what you can't do isn't offered.
 */
object Perms {
    const val ADD_REACTIONS = 1L shl 6
    const val ADMINISTRATOR = 1L shl 3
    const val VIEW_CHANNEL = 1L shl 10
    const val SEND_MESSAGES = 1L shl 11
    const val MANAGE_MESSAGES = 1L shl 13
    const val EMBED_LINKS = 1L shl 14
    const val ATTACH_FILES = 1L shl 15
    const val READ_MESSAGE_HISTORY = 1L shl 16
    const val MENTION_EVERYONE = 1L shl 17
    const val USE_EXTERNAL_EMOJIS = 1L shl 18
    const val CONNECT = 1L shl 20
    const val SPEAK = 1L shl 21
    const val MANAGE_THREADS = 1L shl 34
    const val CREATE_PUBLIC_THREADS = 1L shl 35
    const val SEND_MESSAGES_IN_THREADS = 1L shl 38
    const val PIN_MESSAGES = 1L shl 51
    const val ALL = -1L

    /** The server-wide permissions of a member with [myRoles] (the @everyone role's ID is the server's). */
    fun base(guild: Long, owner: Long?, me: Long, myRoles: List<Long>, roles: List<Role>): Long {
        if (owner == me) return ALL
        var p = roles.firstOrNull { it.id == guild }?.permissions ?: 0
        for (r in roles) if (r.id in myRoles) p = p or r.permissions
        return if (p and ADMINISTRATOR != 0L) ALL else p
    }

    /** The permissions in a channel with [overwrites], from the server-wide ones. */
    fun channel(base: Long, guild: Long, me: Long, myRoles: List<Long>, overwrites: List<Overwrite>): Long {
        if (base and ADMINISTRATOR != 0L || base == ALL) return ALL
        var p = base
        overwrites.firstOrNull { it.id == guild && it.kind == 0 }?.let { p = (p and it.deny.inv()) or it.allow }
        var allow = 0L
        var deny = 0L
        for (o in overwrites) if (o.kind == 0 && o.id != guild && o.id in myRoles) {
            allow = allow or o.allow
            deny = deny or o.deny
        }
        p = (p and deny.inv()) or allow
        overwrites.firstOrNull { it.kind == 1 && it.id == me }?.let { p = (p and it.deny.inv()) or it.allow }
        // Without seeing the channel, nothing else in it counts.
        return if (p and VIEW_CHANNEL == 0L) 0 else p
    }

    /** A timed-out member may only read. */
    fun timedOut(p: Long): Long = if (p == ALL) p else p and (VIEW_CHANNEL or READ_MESSAGE_HISTORY)
}
