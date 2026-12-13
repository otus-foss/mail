package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.messages.data.COMMENT_START
import com.otusfoss.mail.core.messages.data.VOID
import com.otusfoss.mail.core.messages.data.commentEnd
import com.otusfoss.mail.core.messages.data.htmlAttributes
import com.otusfoss.mail.core.messages.data.tagEnd
import com.otusfoss.mail.core.tracking.domain.Parcel

/** Read each tag once. Keep properties inside their own Order or ParcelDelivery scope. */
internal fun parcelMarkup(body: String): List<Parcel> {
    val html = body.take(MARKUP_LIMIT)
    if (!html.contains("trackingNumber", ignoreCase = true)) return emptyList()
    return ParcelReader(html).read()
}

private class ParcelReader(
    private val html: String,
) {
    private val parcels = mutableListOf<Parcel>()
    private val scopes = mutableListOf<Scope>()

    fun read(): List<Parcel> {
        var index = 0
        while (index < html.length && parcels.size < MAX_PARCELS && scopes.size < MAX_DEPTH) {
            val start = html.indexOf('<', index)
            if (start < 0) break
            scopes.lastOrNull()?.text(html.substring(index, start))
            index = if (html.startsWith(COMMENT_START, start)) html.commentEnd(start) else tag(start)
        }
        return parcels
    }

    private fun tag(start: Int): Int {
        val end = html.tagEnd(start + 1)
        if (html[end - 1] != '>') return html.length
        val tag = html.substring(start + 1, end - 1)
        val name = tag.takeWhile { !it.isWhitespace() }.lowercase().removeSuffix("/")
        val nested = scopes.isNotEmpty() || tag.contains("itemtype", ignoreCase = true)
        when {
            name.startsWith('/') -> scopes.close(name.drop(1), parcels)
            name !in RAW && nested -> scopes.open(name, tag)
        }
        return if (name in RAW) raw(name, tag, end) else end
    }

    private fun raw(
        name: String,
        tag: String,
        start: Int,
    ): Int {
        val end = html.indexOf("</$name", start, ignoreCase = true)
        if (end < 0) return html.length
        if (name == "script" && htmlAttributes(tag).toMap()["type"].equals("application/ld+json", true)) {
            parcels.addAll(jsonParcels(html.substring(start, end)).take(MAX_PARCELS - parcels.size))
        }
        return html.tagEnd(end + 2)
    }
}

private fun MutableList<Scope>.open(
    name: String,
    tag: String,
) {
    val attrs = htmlAttributes(tag).toMap()
    val type = attrs["itemtype"]?.removePrefix("https://")?.removePrefix("http://")
    val owner = lastOrNull()
    val prop = attrs["itemprop"]
    val parcel = if (type in PARCEL_TYPES) mutableMapOf() else owner?.parcel ?: return
    val key =
        when {
            prop == "name" && owner?.property == "carrier" -> "carrier"
            prop in STATUS_FIELDS && owner?.property == "deliveryStatus" -> "deliveryStatus"
            prop in PROVIDERS -> "carrier"
            else -> prop
        }
    val scope = Scope(name, key, parcel, type)
    val value = attrs["content"] ?: attrs["href"] ?: attrs["datetime"]
    if (value != null) scope.text(value)
    if (name !in VOID && !tag.endsWith('/')) add(scope)
}

private fun MutableList<Scope>.close(
    name: String,
    parcels: MutableList<Parcel>,
) {
    if (lastOrNull()?.tag != name) return
    val scope = removeAt(lastIndex)
    val fields = scope.parcel
    if (scope.type == ORDER && scope.property == "partOfOrder" && "orderStatus" in fields) {
        lastOrNull()?.parcel?.set("parentOrderStatus", fields.getValue("orderStatus"))
    }
    val number = fields["trackingNumber"]?.takeIf { scope.type in PARCEL_TYPES } ?: return
    val orderStatus = fields["orderStatus"] ?: fields["parentOrderStatus"]
    parcels.add(
        Parcel(
            number,
            fields["carrier"],
            fields["trackingUrl"],
            fields["deliveryStatus"] ?: orderStatus?.substringAfterLast('/'),
            arrivalFrom = fields["expectedArrivalFrom"],
            arrivalUntil = fields["expectedArrivalUntil"],
        ),
    )
}

private class Scope(
    val tag: String,
    val property: String?,
    val parcel: MutableMap<String, String>,
    val type: String?,
) {
    fun text(value: String) {
        if (property == null || value.isBlank()) return
        val content = value.trim().replace("&amp;", "&")
        val previous = parcel[property]
        // Conflicting numbers in a single scope must not leave a plausible first number.
        if (previous == null) {
            parcel[property] = content
        } else if (property == "trackingNumber" && previous != content) {
            parcel[property] = ""
        }
    }
}

private const val MARKUP_LIMIT = 200_000
private const val MAX_DEPTH = 64
internal const val MAX_PARCELS = 32
private val PROVIDERS = setOf("carrier", "provider", "deliveryCompany")
private val STATUS_FIELDS = setOf("name", "description")
private val RAW = setOf("script", "style", "template", "title")
private const val ORDER = "schema.org/Order"
private val PARCEL_TYPES = setOf(ORDER, "schema.org/ParcelDelivery")
