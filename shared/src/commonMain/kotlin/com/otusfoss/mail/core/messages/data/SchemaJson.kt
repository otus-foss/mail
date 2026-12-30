package com.otusfoss.mail.core.messages.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * The items of one JSON-LD script; none when it is not JSON or nests deeper than [MAX_JSON_DEPTH].
 * Character references in its strings are decoded once, as microdata's are.
 */
internal fun jsonLdItems(script: String): List<JsonObject> {
    val json = script.unwrappedJson()?.takeIf { it.hasBoundedDepth() } ?: return emptyList()
    return parsed(json)
        ?.items()
        ?.take(MAX_ITEMS)
        ?.map { it.normalized() }
        ?.toList()
        .orEmpty()
}

private fun parsed(json: String): JsonElement? =
    try {
        LENIENT.parseToJsonElement(json)
    } catch (expected: SerializationException) {
        null
    }

/** A schema.org name without the address or prefix in front of it, such as `FlightReservation`. */
internal fun plainName(name: String): String = name.replaceFirst(SCHEMA_PREFIX, "")

/** The JSON itself, without the comment, CDATA marks, or semicolon a sender puts around it. */
private fun String.unwrappedJson(): String? {
    val script = replace("<![CDATA[", "").replace("]]>", "")
    val start = script.indexOfFirst { it == '{' || it == '[' }
    val end = script.indexOfLast { it == '}' || it == ']' }
    return if (start < 0 || end < start) null else script.substring(start, end + 1)
}

/** Bounds the nesting before the recursive JSON parser sees text from an arbitrary sender. */
private fun String.hasBoundedDepth(): Boolean {
    var depth = 0
    var quoted = false
    var escaped = false
    for (char in this) {
        when {
            escaped -> escaped = false
            quoted && char == '\\' -> escaped = true
            char == '"' -> quoted = !quoted
            !quoted && char in "[{" -> depth++
            !quoted && char in "]}" -> depth--
        }
        if (depth !in 0..MAX_JSON_DEPTH) return false
    }
    return depth == 0
}

/** The typed objects a script holds: itself, or those of its array or `@graph`. */
private fun JsonElement.items(): Sequence<JsonObject> =
    when (this) {
        is JsonArray -> asSequence().flatMap { it.items() }
        is JsonObject -> sequenceOf(this).filter { "@type" in it } + this["@graph"]?.items().orEmpty()
        else -> emptySequence()
    }

/** The object with plain type names, and its strings as a browser would show them. */
private fun JsonObject.normalized(): JsonObject =
    JsonObject(mapValues { (key, value) -> if (key == "@type") value.asTypes() else value.normalized() })

private fun JsonElement.normalized(): JsonElement =
    when (this) {
        is JsonObject -> normalized()
        is JsonArray -> JsonArray(map { it.normalized() })
        is JsonPrimitive -> if (isString) JsonPrimitive(content.decodeReferences()) else this
    }

private fun JsonElement.asTypes(): JsonElement =
    when (this) {
        is JsonPrimitive -> if (isString) JsonPrimitive(plainName(content.decodeReferences())) else this
        is JsonArray -> JsonArray(map { it.asTypes() })
        else -> this
    }

/** Senders often leave a comma after the last entry. */
@OptIn(ExperimentalSerializationApi::class)
private val LENIENT = Json { allowTrailingComma = true }

private const val MAX_JSON_DEPTH = 32
private val SCHEMA_PREFIX = Regex("""^(?:https?://(?:www\.)?schema\.org/|schema:)""", RegexOption.IGNORE_CASE)
