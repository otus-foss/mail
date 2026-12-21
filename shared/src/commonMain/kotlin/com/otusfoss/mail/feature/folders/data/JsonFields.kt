package com.otusfoss.mail.feature.folders.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** A stored condition or action: its [kind], then its [fields], leaving out the null ones. */
internal fun kindJson(
    kind: String,
    vararg fields: Pair<String, JsonElement?>,
): JsonObject =
    JsonObject(
        mapOf("kind" to JsonPrimitive(kind)) +
            fields.mapNotNull { (name, value) -> value?.let { name to it } },
    )

/** This object when it has no keys but `kind` and [keys]; null otherwise. */
internal fun JsonObject.only(vararg keys: String): JsonObject? =
    takeIf { json -> json.keys.all { it == "kind" || it in keys } }

/** Whether [key] is missing or holds what [read] reads, so a wrong value never reads as a default. */
internal fun JsonObject.typed(
    key: String,
    read: JsonObject.(String) -> Any?,
): Boolean = key !in this || read(key) != null

internal fun JsonObject.text(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

internal fun JsonObject.long(key: String): Long? = (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.longOrNull

internal fun JsonObject.bool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull

internal fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
