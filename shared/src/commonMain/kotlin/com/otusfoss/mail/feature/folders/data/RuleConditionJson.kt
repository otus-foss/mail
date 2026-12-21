package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.CategoryPath
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.TextMatch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/** A v3 condition as JSON. Stored names are fixed, so renaming Kotlin values never changes saved rules. */
internal fun Condition.toJson(): JsonObject =
    when (this) {
        is Condition.AllOf -> kindJson("allOf", "conditions" to conditions.toJson())
        is Condition.AnyOf -> kindJson("anyOf", "conditions" to conditions.toJson())
        is Condition.Not -> kindJson("not", "condition" to condition.toJson())
        is Condition.Leaf -> leafJson()
    }

private fun List<Condition>.toJson() = JsonArray(map { it.toJson() })

private fun Condition.Leaf.leafJson(): JsonObject =
    when (this) {
        is Condition.Address -> addressJson()
        is Condition.Header -> kindJson("header", "name" to JsonPrimitive(name), "match" to match.toJson())
        is Condition.MailingList -> kindJson("list", "id" to JsonPrimitive(listId))
        is Condition.Body -> kindJson("body", "match" to match.toJson())
        is Condition.Attachment -> kindJson("attachment", "type" to type?.toJson(), "name" to name?.toJson())
        is Condition.Size -> kindJson("size", "over" to JsonPrimitive(over), "bytes" to JsonPrimitive(bytes))
        is Condition.When -> whenJson()
        is Condition.SpamScore -> kindJson("spam", "score" to JsonPrimitive(minScore))
        is Condition.InFolder -> kindJson("inFolder", "folder" to JsonPrimitive(folderId))
        Condition.KnownSender -> kindJson("knownSender")
        is Condition.InCategory -> path.toJson()
        is Condition.HasRelevance -> kindJson("relevance", "value" to JsonPrimitive(relevance.storageValue))
    }

internal fun TextMatch.toJson(): JsonObject = kindJson(kind.wire, "value" to JsonPrimitive(value))

/** A category condition or action, which both name the same path. */
internal fun CategoryPath.toJson(): JsonObject =
    kindJson("category", "group" to JsonPrimitive(group), "subgroup" to subgroup?.let(::JsonPrimitive))

private fun Condition.Address.addressJson(): JsonObject =
    kindJson(
        "address",
        "field" to JsonPrimitive(field.wire),
        "match" to JsonPrimitive(match.wire),
        "value" to JsonPrimitive(match.value),
    )

private fun Condition.When.whenJson(): JsonObject =
    kindJson(
        "when",
        "days" to JsonArray(days.map { it.ordinal + 1 }.sorted().map { JsonPrimitive(it) }),
        "start" to range?.let { JsonPrimitive(it.start.toString()) },
        "end" to range?.let { JsonPrimitive(it.end.toString()) },
        "outside" to JsonPrimitive(outside),
    )
