package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.TimeRange
import com.otusfoss.mail.feature.folders.domain.allOrNull
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** The days and times, or null when one cannot be read or only one end of the time range is there. */
internal fun JsonObject.toWhen(): Condition.When? {
    val start = time("start")
    val end = time("end")
    val readable =
        typed("start", JsonObject::time) && typed("end", JsonObject::time) && typed("outside", JsonObject::bool)
    val range = if (start != null && end != null) TimeRange(start, end) else null
    return days()
        ?.takeIf { readable && (start == null) == (end == null) }
        ?.let { Condition.When(it, range, bool("outside") ?: false) }
}

private fun JsonObject.days(): Set<DayOfWeek>? =
    (this["days"] as? JsonArray)
        ?.map { day -> (day as? JsonPrimitive)?.longOrNull?.let { DayOfWeek.entries.getOrNull(it.toInt() - 1) } }
        ?.allOrNull()
        ?.toSet()

private fun JsonObject.time(key: String): LocalTime? =
    text(key)?.let {
        runCatching { LocalTime.parse(it) }.getOrNull()
    }
