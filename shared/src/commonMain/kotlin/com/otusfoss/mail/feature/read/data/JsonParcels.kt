package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.tracking.domain.Parcel
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal fun jsonParcels(source: String): List<Parcel> {
    if (!source.boundedDepth()) return emptyList()
    return try {
        val root = Json.parseToJsonElement(source)
        buildList { collectParcels(root) }
    } catch (expected: SerializationException) {
        emptyList()
    }
}

private fun MutableList<Parcel>.collectParcels(value: JsonElement) {
    if (size >= MAX_PARCELS) return
    if (value is JsonObject) {
        if (value.hasType("Order") || value.hasType("ParcelDelivery")) addAll(value.parcels().take(MAX_PARCELS - size))
        value.values.forEach { collectParcels(it) }
    } else if (value is JsonArray) {
        value.forEach { collectParcels(it) }
    }
}

private fun JsonObject.hasType(type: String): Boolean =
    this["@type"].values().any { it.text()?.substringAfterLast('/') == type }

private fun JsonObject.parcels(): List<Parcel> {
    val carrier = this["carrier"] ?: this["provider"] ?: this["deliveryCompany"]
    val event = this["deliveryStatus"].values().lastOrNull()
    val order = (this["partOfOrder"] as? JsonObject)?.takeIf { it.hasType("Order") }
    val status = event.text() ?: (this["orderStatus"] ?: order?.get("orderStatus")).text()?.substringAfterLast('/')
    return this["trackingNumber"].values().take(MAX_PARCELS).mapNotNull { number ->
        number.text()?.let {
            Parcel(
                it,
                carrier.text(),
                this["trackingUrl"].text(),
                status,
                arrivalFrom = this["expectedArrivalFrom"].text(),
                arrivalUntil = this["expectedArrivalUntil"].text(),
            )
        }
    }
}

private fun JsonElement?.values(): List<JsonElement> = this as? JsonArray ?: listOfNotNull(this)

private fun JsonElement?.text(): String? =
    when (this) {
        is JsonPrimitive -> contentOrNull
        is JsonObject -> (this["name"] ?: this["description"] ?: this["@id"]).text()
        else -> null
    }

/** Bound nesting before the recursive JSON reader sees mail from an arbitrary sender. */
private fun String.boundedDepth(): Boolean {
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

private const val MAX_JSON_DEPTH = 32
