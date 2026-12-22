package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.messages.data.text
import com.otusfoss.mail.core.messages.data.values
import com.otusfoss.mail.core.messages.domain.displayLine
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** The title of a trip, when both of its ends have a name. */
internal fun route(
    from: String?,
    to: String?,
): String? = if (from == null || to == null) null else "$from to $to".cut()

/** A place's name, else its IATA code; a place may also be written as its name alone. */
internal fun JsonElement?.placeName(): String? =
    when (this) {
        is JsonObject -> title("name") ?: title("iataCode")
        is JsonPrimitive -> text()?.displayLine()?.ifEmpty { null }
        else -> null
    }

/** A number such as a flight's or a train's, in one form. */
internal fun JsonObject.number(name: String): String? =
    one(name)
        .text()
        ?.filterNot { it.isWhitespace() }
        ?.lowercase()
        ?.take(NUMBER_LIMIT)
        ?.ifEmpty { null }

/** A name on one line, the first of them when the item gives several. */
internal fun JsonObject.title(name: String): String? =
    this[name]
        .values()
        .firstNotNullOfOrNull { it.text()?.displayLine()?.ifEmpty { null } }
        ?.cut()

/** At most [TITLE_LIMIT] characters, without leaving half of a character that takes two. */
private fun String.cut(): String = take(TITLE_LIMIT).dropLastWhile { it.isHighSurrogate() }.trimEnd()

/** A property's value; null when it stands twice with two different values, which leaves none sure. */
internal fun JsonObject.one(name: String): JsonElement? = this[name].values().distinct().singleOrNull()

internal fun JsonObject.child(name: String): JsonObject? = one(name) as? JsonObject

internal fun JsonObject.stamp(vararg names: String): Stamp? =
    names.firstNotNullOfOrNull { name -> one(name).text()?.let(::parseStamp) }

/** Whether one of [names] writes something where a stamp belongs, and none of them can be read. */
internal fun JsonObject.unreadable(vararg names: String): Boolean =
    stamp(*names) == null && names.any { !one(it).text().isNullOrBlank() }

private const val TITLE_LIMIT = 200
internal const val NUMBER_LIMIT = 100
