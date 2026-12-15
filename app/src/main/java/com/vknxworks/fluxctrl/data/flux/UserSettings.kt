package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Your account settings as Fluxer keeps them (`user_settings` in Ready, USER_SETTINGS_UPDATE): status, custom status, folders. */
object UserSettings {
    data class Folder(val id: Long? = null, val name: String? = null, val color: Long? = null, val guildIds: List<Long> = emptyList())

    data class CustomStatus(val text: String = "", val emojiId: Long = 0, val emojiName: String = "", val expiresAtMs: Long = 0) {
        /** The JSON Fluxer takes (null fields left out). */
        fun toJson(): JsonObject {
            val m = linkedMapOf<String, Any?>("text" to text.ifEmpty { null })
            if (emojiName.isNotEmpty()) m["emoji_name"] = emojiName
            if (emojiId != 0L) m["emoji_id"] = emojiId.toString()
            if (expiresAtMs > 0) m["expires_at"] = isoTime(expiresAtMs)
            return jsonOf(*m.toList().toTypedArray())
        }

        fun active(now: Long = Snowflake.nowMs()): Boolean = (text.isNotEmpty() || emojiName.isNotEmpty()) && (expiresAtMs == 0L || expiresAtMs > now)
    }

    data class Settings(
        val folders: List<Folder> = emptyList(),
        val status: String? = null,
        val customStatus: CustomStatus? = null,
        val raw: JsonObject = JsonObject(emptyMap()),
    )

    fun customStatus(v: JsonElement?): CustomStatus? {
        if (v !is JsonObject) return null
        return CustomStatus(
            text = v["text"].str().orEmpty(),
            emojiId = v.idOf("emoji_id") ?: 0,
            emojiName = v["emoji_name"].str().orEmpty(),
            expiresAtMs = parseTimeMs(v["expires_at"].str()) ?: 0,
        ).takeIf { it.text.isNotEmpty() || it.emojiName.isNotEmpty() }
    }

    /** Reads the settings object; [old] for a partial update. */
    fun parse(v: JsonElement?, old: Settings = Settings()): Settings {
        val o = v as? JsonObject ?: return old
        val raw = JsonObject(old.raw + o)
        var folders = raw["guild_folders"].arr().map { f ->
            Folder(f.idOf("id"), f["name"].str(), f["color"].long(), f["guild_ids"].arr().mapNotNull { it.id() })
        }
        if (folders.isEmpty()) folders = raw["guild_positions"].arr().mapNotNull { it.id() }.map { Folder(guildIds = listOf(it)) }
        return Settings(
            folders = folders,
            status = raw["status"].str(),
            customStatus = customStatus(raw["custom_status"]),
            raw = raw,
        )
    }
}

/** Unix ms to ISO 8601 (UTC). */
fun isoTime(ms: Long): String = java.time.Instant.ofEpochMilli(ms).toString()
