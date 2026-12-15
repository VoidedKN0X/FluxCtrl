package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * A Fluxer server as it announces itself in `/.well-known/fluxer`: its API, Gateway and media addresses, how people
 * sign in (email or username), whether it has voice and its limits. fluxer.com or any self-hosted Fluxer.
 */
@Serializable
data class Instance(
    /** What you typed, normalised ("https://fluxer.com"). */
    val origin: String = "",
    val api: String = "",
    val gateway: String = "",
    val media: String = "",
    val invite: String = "",
    val webapp: String = "",
    val name: String = "Fluxer",
    /** "email" or "username". */
    val accountIdentity: String = "email",
    val registrationMode: String = "",
    val captcha: String = "",
    val voice: Boolean = false,
    val sso: Boolean = false,
    val maxMessageLength: Int = 2000,
    val maxAttachmentSize: Long = 25L * 1024 * 1024,
) {
    val host: String get() = origin.substringAfter("://").substringBefore('/')

    companion object {
        const val DEFAULT = "fluxer.com"

        /** "fluxer.com" → "https://fluxer.com"; keeps http:// for a local test server; only scheme, host and port. */
        fun normalise(input: String): String {
            val s = input.trim().trimEnd('/')
            val full = if (s.startsWith("http://") || s.startsWith("https://")) s else "https://$s"
            val scheme = full.substringBefore("://")
            return "$scheme://${full.substringAfter("://").substringBefore('/')}"
        }

        /** Reads a `/.well-known/fluxer` answer; null when it isn't one. */
        fun parse(origin: String, v: JsonElement): Instance? {
            fun ep(k: String) = v["endpoints"][k].str().orEmpty().trimEnd('/')
            val api = ep("api_public").ifEmpty { ep("api") }
            if (api.isEmpty() || ep("gateway").isEmpty()) return null
            fun limit(k: String): Long? = v["limits"]["rules"].arr().firstOrNull { it["id"].str() == "default" }?.get("overrides")?.get(k).long()
            return Instance(
                origin = origin,
                api = api,
                gateway = ep("gateway"),
                media = ep("media"),
                invite = ep("invite"),
                webapp = ep("webapp"),
                name = v["app_public"]["branding"]["product_name"].str()?.takeIf { it.isNotEmpty() } ?: "Fluxer",
                accountIdentity = v["features"]["account_identity"].str()?.takeIf { it.isNotEmpty() } ?: "email",
                registrationMode = v["registration"]["mode"].str().orEmpty(),
                captcha = v["captcha"]["provider"].str().orEmpty(),
                voice = v["features"]["voice_enabled"].bool() ?: false,
                sso = v["sso"]["enabled"].bool() ?: false,
                maxMessageLength = (limit("max_message_length") ?: 2000).toInt(),
                maxAttachmentSize = limit("max_attachment_file_size") ?: (25L * 1024 * 1024),
            )
        }
    }
}
