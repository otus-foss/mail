package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.CategoryPath
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.Relevance
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.TimeRange
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

/** A v3 condition as JSON. Stored names are fixed, so renaming Kotlin values never changes saved rules. */
internal fun Condition.toJson(): JsonObject =
    buildJsonObject {
        when (val condition = this@toJson) {
            is Condition.AllOf -> {
                group("allOf", condition.conditions)
            }

            is Condition.AnyOf -> {
                group("anyOf", condition.conditions)
            }

            is Condition.Not -> {
                kind("not")
                put("condition", condition.condition.toJson())
            }

            is Condition.Address -> {
                kind("address")
                put("field", condition.field.wire)
                put("match", condition.match.wire)
                put("value", condition.match.value)
            }

            is Condition.Header -> {
                kind("header")
                put("name", condition.name)
                match(condition.match)
            }

            is Condition.MailingList -> {
                kind("list")
                put("id", condition.listId)
            }

            is Condition.Body -> {
                kind("body")
                match(condition.match)
            }

            is Condition.Attachment -> {
                kind("attachment")
                condition.type?.let { put("type", it.toJson()) }
                condition.name?.let { put("name", it.toJson()) }
            }

            is Condition.Size -> {
                kind("size")
                put("over", condition.over)
                put("bytes", condition.bytes)
            }

            is Condition.When -> {
                whenJson(condition)
            }

            is Condition.SpamScore -> {
                kind("spam")
                put("score", condition.minScore)
            }

            is Condition.InFolder -> {
                kind("inFolder")
                put("folder", condition.folderId)
            }

            Condition.KnownSender -> {
                kind("knownSender")
            }

            is Condition.InCategory -> {
                kind("category")
                path(condition.path)
            }

            is Condition.HasRelevance -> {
                kind("relevance")
                put("value", condition.relevance.storageValue)
            }
        }
    }

/**
 * The condition, or null when it holds a kind, field, or value this version does not know. A rule
 * with such a condition stays read-only, so this version never weakens it by writing it back.
 */
internal fun JsonObject.toCondition(): Condition? =
    when (text("kind")) {
        "allOf" -> only("conditions")?.list("conditions")?.let { Condition.AllOf(it) }
        "anyOf" -> only("conditions")?.list("conditions")?.let { Condition.AnyOf(it) }
        "not" -> only("condition")?.obj("condition")?.toCondition()?.let { Condition.Not(it) }
        "address" -> only("field", "match", "value")?.address()
        "header" -> only("name", "match")?.header()
        "list" -> only("id")?.text("id")?.let { Condition.MailingList(it) }
        "body" -> only("match")?.match()?.let { Condition.Body(it) }
        "attachment" -> only("type", "name")?.attachment()
        "size" -> only("over", "bytes")?.size()
        "when" -> only("days", "start", "end", "outside")?.toWhen()
        "spam" -> only("score")?.long("score")?.let { Condition.SpamScore(it.toInt()) }
        "inFolder" -> only("folder")?.text("folder")?.let { Condition.InFolder(it) }
        "knownSender" -> only()?.let { Condition.KnownSender }
        "category" -> only("group", "subgroup")?.path()?.let { Condition.InCategory(it) }
        "relevance" -> only("value")?.relevance()
        else -> null
    }

internal fun TextMatch.toJson(): JsonObject =
    buildJsonObject {
        put("kind", kind.wire)
        put("value", value)
    }

internal fun JsonObject.toTextMatch(): TextMatch? {
    val kind = only("kind", "value")?.text("kind")?.let { MatchKind.entries.wired(it) } ?: return null
    return text("value")?.let { TextMatch(kind, it) }
}

internal fun JsonObjectBuilder.path(path: CategoryPath) {
    put("group", path.group)
    path.subgroup?.let { put("subgroup", it) }
}

internal fun JsonObject.path(): CategoryPath? =
    text("group")?.takeIf { typed("subgroup", JsonObject::text) }?.let { CategoryPath(it, text("subgroup")) }

private fun JsonObjectBuilder.kind(name: String) = put("kind", name)

private fun JsonObjectBuilder.group(
    name: String,
    conditions: List<Condition>,
) {
    kind(name)
    putJsonArray("conditions") { conditions.forEach { add(it.toJson()) } }
}

private fun JsonObjectBuilder.match(match: TextMatch) = put("match", match.toJson())

private fun JsonObjectBuilder.whenJson(condition: Condition.When) {
    kind("when")
    putJsonArray("days") {
        condition.days
            .map { it.ordinal + 1 }
            .sorted()
            .forEach { add(JsonPrimitive(it)) }
    }
    condition.range?.let { put("start", it.start.toString()) }
    condition.range?.let { put("end", it.end.toString()) }
    put("outside", condition.outside)
}

private fun JsonObject.address(): Condition.Address? {
    val field = text("field")?.let { AddressField.entries.wired(it) } ?: return null
    val match = text("match")?.let { kind -> text("value")?.let { addressMatch(kind, it) } } ?: return null
    return Condition.Address(field, match)
}

private fun JsonObject.match(): TextMatch? = obj("match")?.toTextMatch()

private fun JsonObject.header(): Condition.Header? {
    val name = text("name") ?: return null
    return match()?.let { Condition.Header(name, it) }
}

private fun JsonObject.relevance(): Condition.HasRelevance? =
    text("value")
        ?.let { value -> Relevance.entries.firstOrNull { it.storageValue == value } }
        ?.let { Condition.HasRelevance(it) }

private fun JsonObject.attachment(): Condition.Attachment? {
    if (!typed("type", JsonObject::obj) || !typed("name", JsonObject::obj)) return null
    val type = obj("type")?.let { it.toTextMatch() ?: return null }
    val name = obj("name")?.let { it.toTextMatch() ?: return null }
    return if (type == null && name == null) null else Condition.Attachment(type, name)
}

private fun JsonObject.size(): Condition.Size? {
    val over = bool("over") ?: return null
    return long("bytes")?.let { Condition.Size(over, it) }
}

private fun JsonObject.toWhen(): Condition.When? {
    if (!typed("start", JsonObject::text) || !typed("end", JsonObject::text)) return null
    if (!typed("outside", JsonObject::bool)) return null
    val days =
        (this["days"] as? JsonArray)?.map { day ->
            (day as? JsonPrimitive)?.longOrNull?.let { DayOfWeek.entries.getOrNull(it.toInt() - 1) }
        }
    val start = text("start")?.let { runCatching { LocalTime.parse(it) }.getOrNull() ?: return null }
    val end = text("end")?.let { runCatching { LocalTime.parse(it) }.getOrNull() ?: return null }
    if (days == null || days.any { it == null } || (start == null) != (end == null)) return null
    val range = if (start != null && end != null) TimeRange(start, end) else null
    return Condition.When(days.filterNotNull().toSet(), range, bool("outside") ?: false)
}

private fun JsonObject.list(key: String): List<Condition>? =
    (this[key] as? JsonArray)
        ?.map { (it as? JsonObject)?.toCondition() ?: return null }
        ?.takeIf { it.isNotEmpty() }

/** This object when it has no keys but `kind` and [keys]; null otherwise. */
internal fun JsonObject.only(vararg keys: String): JsonObject? =
    takeIf { json -> json.keys.all { it == "kind" || it in keys } }

/** Whether [key] is missing or holds what [read] reads, so a wrong type never reads as a default. */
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
