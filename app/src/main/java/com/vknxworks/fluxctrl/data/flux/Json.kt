package com.vknxworks.fluxctrl.data.flux

import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNamingStrategy
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * Fluxer's JSON, read leniently: every field has a default, so a field the server adds, drops or nulls never breaks
 * parsing (as FluxCtrl for Linux's serde models). Field names are snake_case.
 */
val DJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
    explicitNulls = false
    encodeDefaults = true
    namingStrategy = JsonNamingStrategy.SnakeCase
}

/** Plain JSON (payloads we build ourselves, keys as written). */
val PlainJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; explicitNulls = false }

// ---------- Reading JsonElements ----------

fun JsonElement?.obj(): JsonObject? = this as? JsonObject
fun JsonElement?.arr(): List<JsonElement> = (this as? JsonArray) ?: emptyList()
operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)
fun JsonElement?.str(): String? = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
fun JsonElement?.long(): Long? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.longOrNull ?: it.doubleOrNull?.toLong() }
fun JsonElement?.double(): Double? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.doubleOrNull
fun JsonElement?.bool(): Boolean? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.booleanOrNull
fun JsonElement?.isNullOrMissing(): Boolean = this == null || this is JsonNull

/** An ID from JSON: a string or a number. */
fun JsonElement?.id(): Long? = (this as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.toLongOrNull()
fun JsonElement?.idOf(key: String): Long? = this[key].id()

fun jsonOf(vararg pairs: Pair<String, Any?>): JsonObject = JsonObject(pairs.associate { (k, v) -> k to toJson(v) })

@Suppress("UNCHECKED_CAST")
fun toJson(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is JsonElement -> v
    is String -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is Boolean -> JsonPrimitive(v)
    is Map<*, *> -> JsonObject((v as Map<String, Any?>).mapValues { toJson(it.value) })
    is Iterable<*> -> JsonArray(v.map { toJson(it) })
    else -> JsonPrimitive(v.toString())
}

/** [a] with [b]'s fields laid over it (partial updates). */
fun JsonObject.merged(b: JsonObject): JsonObject = JsonObject(this + b)

// ---------- Serializers for snowflakes ----------

/** An ID sent as a string (or number), written back as a string. Missing or null is 0. */
object IdSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("cord.Id", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): Long {
        val e = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return decoder.decodeString().toLongOrNull() ?: 0L
        return e.id() ?: 0L
    }
    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString(value.toString())
}

/** An optional ID. */
object OptIdSerializer : KSerializer<Long?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("cord.OptId", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): Long? = (decoder as? JsonDecoder)?.decodeJsonElement()?.id()
    override fun serialize(encoder: Encoder, value: Long?) {
        val j = encoder as? JsonEncoder
        if (value == null) j?.encodeJsonElement(JsonNull) else encoder.encodeString(value.toString())
    }
}

/** A list of IDs (null is empty). */
object IdListSerializer : KSerializer<List<Long>> {
    private val inner = ListSerializer(IdSerializer)
    override val descriptor: SerialDescriptor = inner.descriptor
    override fun deserialize(decoder: Decoder): List<Long> {
        val e = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return emptyList()
        return e.arr().mapNotNull { it.id() }
    }
    override fun serialize(encoder: Encoder, value: List<Long>) = inner.serialize(encoder, value)
}

/** A permission bitfield sent as a decimal string (all 64 bits). */
object BitsSerializer : KSerializer<Long> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("cord.Bits", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): Long {
        val e = (decoder as? JsonDecoder)?.decodeJsonElement() ?: return 0L
        val s = e.text() ?: return 0L
        return s.toULongOrNull()?.toLong() ?: s.toLongOrNull() ?: 0L
    }
    override fun serialize(encoder: Encoder, value: Long) = encoder.encodeString(value.toULong().toString())
}

/** Any JSON value kept as it came (components, nonces). */
object AnyJsonSerializer : KSerializer<JsonElement?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor("cord.Any", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): JsonElement? = (decoder as? JsonDecoder)?.decodeJsonElement()?.takeIf { it !is JsonNull }
    override fun serialize(encoder: Encoder, value: JsonElement?) {
        (encoder as JsonEncoder).encodeJsonElement(value ?: JsonNull)
    }
}
