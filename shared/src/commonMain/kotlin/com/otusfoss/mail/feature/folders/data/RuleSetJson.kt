package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.BuiltInSlot
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RulePhase
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.time.Duration.Companion.seconds

/**
 * The rules one account's block stores as its `otus-rules-v3` JSON line. [sieveHash] is the
 * SHA-256 of the Sieve the app wrote, so a reader detects hand edits without regenerating it.
 * See Core decision 0021.
 */
internal data class StoredRules(
    val rules: List<StoredRule>,
    val tombstones: List<Tombstone> = emptyList(),
    val zone: String = UTC,
    val sieveHash: String? = null,
    /**
     * The line holds something this version cannot keep, such as an unknown top-level field or an
     * unreadable tombstone, so it must not be written again.
     */
    val readOnly: Boolean = false,
)

/**
 * One rule as stored. [rule] is null when it holds something this version does not know; such a
 * rule is read-only and written back as [json], unchanged.
 */
internal data class StoredRule(
    val json: JsonObject,
    val rule: MailRule?,
) {
    val id: String? get() = json.text("id")
    val rev: Long? get() = json.long("rev")

    /** Written beside the actions so that an older version can tell where an unreadable rule runs. */
    val phase: RulePhase? get() = json.text("phase")?.let { RulePhase.entries.wired(it) }
}

/** A deleted rule, kept so that an account that missed the delete cannot bring the rule back. */
internal data class Tombstone(
    val id: String,
    val rev: Long,
    val deleted: LocalDate,
)

internal fun MailRule.toStored(): StoredRule = StoredRule(toJson(), this)

internal fun StoredRules.toJsonLine(): String =
    buildJsonObject {
        put("zone", zone)
        sieveHash?.let { put("sieve", it) }
        putJsonArray("rules") { rules.forEach { add(it.json) } }
        putJsonArray("deleted") {
            tombstones.forEach { tombstone ->
                add(
                    buildJsonObject {
                        put("id", tombstone.id)
                        put("rev", tombstone.rev)
                        put("on", tombstone.deleted.toString())
                    },
                )
            }
        }
    }.toString()

/** Null when [line] is not a JSON object with a rule list. Unreadable rules stay as [StoredRule]s without a rule. */
internal fun parseRulesJson(line: String): StoredRules? {
    val json =
        try {
            Json.parseToJsonElement(line) as? JsonObject
        } catch (expected: SerializationException) {
            null
        }
    val rules = (json?.get("rules") as? JsonArray)?.map { (it as? JsonObject) ?: return null } ?: return null
    val deleted = (json["deleted"] as? JsonArray).orEmpty().map { (it as? JsonObject)?.toTombstone() }
    return StoredRules(
        rules = rules.map { StoredRule(it, it.toRule()) },
        tombstones = deleted.filterNotNull(),
        zone = json.text("zone") ?: UTC,
        sieveHash = json.text("sieve"),
        readOnly = json.keys.any { it !in ROOT_KEYS } || deleted.any { it == null },
    )
}

private fun MailRule.toJson(): JsonObject =
    buildJsonObject {
        put("id", id)
        put("rev", rev)
        put("order", order)
        phase?.let { put("phase", it.wire) }
        if (!enabled) put("enabled", false)
        builtIn?.let { put("builtIn", it.wire) }
        if (stop) put("stop", true)
        put("when", condition.toJson())
        putJsonArray("then") { actions.forEach { add(it.toJson()) } }
    }

/** Null for anything unknown, and for a rule this version could not save, such as mixed phases. */
private fun JsonObject.toRule(): MailRule? {
    val known = takeIf { json -> json.keys.all { it in RULE_KEYS } } ?: return null
    if (!known.typed("enabled", JsonObject::bool) || !known.typed("stop", JsonObject::bool)) return null
    if (!known.typed("builtIn", JsonObject::text) || !known.typed("phase", JsonObject::text)) return null
    val actions = (known["then"] as? JsonArray)?.map { (it as? JsonObject)?.toAction() ?: return null } ?: return null
    val builtIn = known.text("builtIn")?.let { BuiltInSlot.entries.wired(it) ?: return null }
    val rule =
        MailRule(
            id = known.text("id") ?: return null,
            rev = known.long("rev") ?: return null,
            order = known.text("order") ?: return null,
            condition = known.obj("when")?.toCondition() ?: return null,
            actions = actions,
            enabled = known.bool("enabled") ?: true,
            builtIn = builtIn,
            stop = known.bool("stop") ?: false,
        )
    return rule.storedAs(known.text("phase"))
}

/**
 * The rule when it can be saved and was stored in the [phase] it runs in. A phone rule saved
 * before its size, time, attachment, or header test moved to Sieve now runs by the server's
 * marker, which its next save writes. It always notifies, which ends the phone rules anyway, so
 * its `stop` goes.
 */
private fun MailRule.storedAs(phase: String?): MailRule? {
    val marked = phase == RulePhase.Phone.wire && !hasMailActions && phoneUsesMarker
    val read = if (marked) copy(stop = false) else this
    return read.takeIf { it.problems.isEmpty() && (marked || it.phase?.wire == phase) }
}

private fun JsonObject.toTombstone(): Tombstone? {
    val id = text("id") ?: return null
    val rev = long("rev") ?: return null
    return text("on")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { Tombstone(id, rev, it) }
}

private fun RuleAction.toJson(): JsonObject =
    when (this) {
        is RuleAction.FileInto -> {
            action("file", "folder" to JsonPrimitive(folderId))
        }

        is RuleAction.AlsoFile -> {
            action("alsoFile", "folder" to JsonPrimitive(folderId))
        }

        RuleAction.Spam -> {
            action("spam")
        }

        RuleAction.MarkRead -> {
            action("markRead")
        }

        RuleAction.Flag -> {
            action("flag")
        }

        is RuleAction.Label -> {
            action("label", "keyword" to JsonPrimitive(keyword))
        }

        is RuleAction.Forward -> {
            action("forward", "address" to JsonPrimitive(address))
        }

        is RuleAction.Notify -> {
            action("notify", "level" to JsonPrimitive(level.storageValue))
        }

        is RuleAction.PutInCategory -> {
            buildJsonObject {
                put("kind", "category")
                path(path)
            }
        }

        is RuleAction.RelevantFor.Lasting -> {
            action("relevantFor", "seconds" to JsonPrimitive(duration.inWholeSeconds))
        }

        is RuleAction.RelevantFor.UntilField -> {
            action("relevantUntil", "field" to JsonPrimitive(field))
        }

        is RuleAction.Extract -> {
            action("extract", "pattern" to JsonPrimitive(pattern))
        }

        RuleAction.MuteThread -> {
            action("muteThread")
        }
    }

private fun action(
    kind: String,
    vararg fields: Pair<String, JsonPrimitive>,
): JsonObject = JsonObject(mapOf("kind" to JsonPrimitive(kind)) + fields)

private fun JsonObject.toAction(): RuleAction? =
    when (text("kind")) {
        "file" -> only("folder")?.text("folder")?.let { RuleAction.FileInto(it) }
        "alsoFile" -> only("folder")?.text("folder")?.let { RuleAction.AlsoFile(it) }
        "spam" -> only()?.let { RuleAction.Spam }
        "markRead" -> only()?.let { RuleAction.MarkRead }
        "flag" -> only()?.let { RuleAction.Flag }
        "label" -> only("keyword")?.text("keyword")?.let { RuleAction.Label(it) }
        "forward" -> only("address")?.text("address")?.let { RuleAction.Forward(it) }
        "notify" -> only("level")?.notifyLevel()?.let { RuleAction.Notify(it) }
        "category" -> only("group", "subgroup")?.path()?.let { RuleAction.PutInCategory(it) }
        "relevantFor" -> only("seconds")?.long("seconds")?.let { RuleAction.RelevantFor.Lasting(it.seconds) }
        "relevantUntil" -> only("field")?.text("field")?.let { RuleAction.RelevantFor.UntilField(it) }
        "extract" -> only("pattern")?.text("pattern")?.let { RuleAction.Extract(it) }
        "muteThread" -> only()?.let { RuleAction.MuteThread }
        else -> null
    }

private fun JsonObject.notifyLevel(): NotifyLevel? =
    text("level")?.let { level -> NotifyLevel.entries.firstOrNull { it.storageValue == level } }

private val RULE_KEYS = setOf("id", "rev", "order", "phase", "enabled", "builtIn", "stop", "when", "then")

private val ROOT_KEYS = setOf("zone", "sieve", "rules", "deleted")
