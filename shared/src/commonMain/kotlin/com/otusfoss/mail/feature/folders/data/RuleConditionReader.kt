package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.CategoryPath
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.Relevance
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.allOrNull
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * The condition, or null when it holds a kind, field, or value this version does not know. A rule
 * with such a condition stays read-only, so this version never weakens it by writing it back.
 */
internal fun JsonObject.toCondition(): Condition? = CONDITION_READERS[text("kind")]?.invoke(this)

private val CONDITION_READERS: Map<String, JsonObject.() -> Condition?> =
    mapOf(
        "allOf" to { only("conditions")?.conditions()?.let { Condition.AllOf(it) } },
        "anyOf" to { only("conditions")?.conditions()?.let { Condition.AnyOf(it) } },
        "not" to { only("condition")?.obj("condition")?.toCondition()?.let { Condition.Not(it) } },
        "address" to { only("field", "match", "value")?.address() },
        "header" to { only("name", "match")?.header() },
        "list" to { only("id")?.text("id")?.let { Condition.MailingList(it) } },
        "body" to { only("match")?.textMatch("match")?.let { Condition.Body(it) } },
        "attachment" to { only("type", "name")?.attachment() },
        "size" to { only("over", "bytes")?.size() },
        "when" to { only("days", "start", "end", "outside")?.toWhen() },
        "spam" to { only("score")?.long("score")?.let { Condition.SpamScore(it.toInt()) } },
        "inFolder" to { only("folder")?.text("folder")?.let { Condition.InFolder(it) } },
        "knownSender" to { only()?.let { Condition.KnownSender } },
        "category" to { only("group", "subgroup")?.path()?.let { Condition.InCategory(it) } },
        "relevance" to { only("value")?.relevance() },
    )

internal fun JsonObject.toTextMatch(): TextMatch? {
    val kind = only("kind", "value")?.text("kind")?.let { MatchKind.entries.wired(it) }
    val value = text("value")
    return if (kind == null || value == null) null else TextMatch(kind, value)
}

internal fun JsonObject.path(): CategoryPath? =
    text("group")?.takeIf { typed("subgroup", JsonObject::text) }?.let { CategoryPath(it, text("subgroup")) }

private fun JsonObject.textMatch(key: String): TextMatch? = obj(key)?.toTextMatch()

private fun JsonObject.conditions(): List<Condition>? =
    (this["conditions"] as? JsonArray)
        ?.map { (it as? JsonObject)?.toCondition() }
        ?.allOrNull()
        ?.takeIf { it.isNotEmpty() }

private fun JsonObject.address(): Condition.Address? {
    val field = text("field")?.let { AddressField.entries.wired(it) }
    val match = text("match")?.let { kind -> text("value")?.let { addressMatch(kind, it) } }
    return if (field == null || match == null) null else Condition.Address(field, match)
}

private fun JsonObject.header(): Condition.Header? {
    val name = text("name")
    val match = textMatch("match")
    return if (name == null || match == null) null else Condition.Header(name, match)
}

private fun JsonObject.relevance(): Condition.HasRelevance? =
    text("value")
        ?.let { value -> Relevance.entries.firstOrNull { it.storageValue == value } }
        ?.let { Condition.HasRelevance(it) }

private fun JsonObject.attachment(): Condition.Attachment? =
    takeIf { typed("type", JsonObject::textMatch) && typed("name", JsonObject::textMatch) }
        ?.let { Condition.Attachment(textMatch("type"), textMatch("name")) }
        ?.takeIf { it.type != null || it.name != null }

private fun JsonObject.size(): Condition.Size? {
    val over = bool("over")
    val bytes = long("bytes")
    return if (over == null || bytes == null) null else Condition.Size(over, bytes)
}
