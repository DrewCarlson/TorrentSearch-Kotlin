package torrentsearch.internal

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// The sites change between numbers and strings for the same field, and a single
// odd value must not lose the whole page. That's why nothing is mapped to classes.

/** Null when the text isn't JSON, like an HTML page. */
internal fun parseJson(text: String): JsonElement? = try {
    Json.parseToJsonElement(text)
} catch (_: SerializationException) {
    null
}

internal fun JsonObject.text(key: String): String? =
    (get(key) as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.trim()?.ifEmpty { null }

internal fun JsonObject.long(key: String): Long? = text(key)?.toLongOrNull()

internal fun JsonObject.int(key: String): Int? = text(key)?.toIntOrNull()

internal fun JsonObject.obj(key: String): JsonObject? = get(key) as? JsonObject

/** Null when it's missing, but empty when the site sends `null`. */
internal fun JsonObject.objects(key: String): List<JsonObject>? = when (val value = get(key)) {
    is JsonArray -> value.filterIsInstance<JsonObject>()
    is JsonNull -> emptyList()
    else -> null
}
