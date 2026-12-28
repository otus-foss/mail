package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.messages.data.hasType
import com.otusfoss.mail.core.messages.data.schemaItems
import com.otusfoss.mail.core.messages.data.text
import com.otusfoss.mail.core.messages.data.values
import com.otusfoss.mail.core.tracking.domain.Parcel
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** The parcels of the Order and ParcelDelivery items in a mail's markup, nested ones too. */
internal fun parcelMarkup(body: String): List<Parcel> {
    // Most mail names no number, which saves reading its markup.
    if (!body.contains("trackingNumber", ignoreCase = true)) return emptyList()
    return buildList { schemaItems(body).forEach { collectParcels(it) } }
}

private fun MutableList<Parcel>.collectParcels(value: JsonElement) {
    if (size >= MAX_PARCELS) return
    if (value is JsonObject) {
        if (value.hasType("Order") || value.hasType("ParcelDelivery")) {
            addAll(value.parcels().filterNot { it in this }.take(MAX_PARCELS - size))
        }
        value.values.forEach { collectParcels(it) }
    } else if (value is JsonArray) {
        value.forEach { collectParcels(it) }
    }
}

/** A parcel for each number the item gives, so that two different ones leave none plausible. */
private fun JsonObject.parcels(): List<Parcel> {
    val carrier = this["carrier"] ?: this["provider"] ?: this["deliveryCompany"]
    val event = this["deliveryStatus"].values().lastOrNull()
    val order = (this["partOfOrder"] as? JsonObject)?.takeIf { it.hasType("Order") }
    val status = event.text() ?: (this["orderStatus"] ?: order?.get("orderStatus")).agreed()?.substringAfterLast('/')
    // Each number once before the limit, so that repeats cannot push a different one out of sight.
    val numbers = this["trackingNumber"].values().mapNotNull { it.text() }.distinct()
    return numbers.take(MAX_PARCELS).map {
        Parcel(
            it,
            carrier.agreed(),
            this["trackingUrl"].agreed(),
            status,
            arrivalFrom = this["expectedArrivalFrom"].agreed(),
            arrivalUntil = this["expectedArrivalUntil"].agreed(),
        )
    }
}

/** A field's text, however often the item repeats it; null when it gives none, or two that differ. */
private fun JsonElement?.agreed(): String? =
    values()
        .mapNotNull { it.text()?.ifBlank { null } }
        .distinct()
        .singleOrNull()

internal const val MAX_PARCELS = 32
