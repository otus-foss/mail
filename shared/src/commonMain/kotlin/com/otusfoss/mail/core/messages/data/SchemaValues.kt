package com.otusfoss.mail.core.messages.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/** Reads the items [schemaItems] returns. A property holds one value or an array of them. */
internal fun JsonElement?.values(): List<JsonElement> = this as? JsonArray ?: listOfNotNull(this)

/** A property's text: a string or number itself, else an object's value, name, description, or id. */
internal fun JsonElement?.text(): String? =
    when (this) {
        is JsonPrimitive -> contentOrNull
        is JsonObject -> (this["@value"] ?: this["name"] ?: this["description"] ?: this["@id"]).text()
        else -> null
    }

internal fun JsonObject.hasType(type: String): Boolean = this["@type"].values().any { it.text() == type }
