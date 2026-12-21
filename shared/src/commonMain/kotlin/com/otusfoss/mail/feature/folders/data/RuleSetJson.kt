package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.BuiltInSlot
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.domain.allOrNull
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray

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
) {
    /** Whether a save would lose or weaken something this version cannot read. */
    val unreadable: Boolean get() = readOnly || rules.any { it.rule == null && it.phase != RulePhase.Phone }
}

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
    val rules = (json?.get("rules") as? JsonArray)?.map { it as? JsonObject }?.allOrNull()
    if (json == null || rules == null) return null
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
        builtIn?.let { put("builtIn", it.wire) }
        if (stop) put("stop", true)
        put("when", condition.toJson())
        putJsonArray("then") { actions.forEach { add(it.toJson()) } }
    }

/** Null for anything unknown, and for a rule this version could not save, such as mixed phases. */
private fun JsonObject.toRule(): MailRule? {
    val condition = obj("when")?.toCondition()
    val actions = (this["then"] as? JsonArray)?.map { (it as? JsonObject)?.toAction() }?.allOrNull()
    return if (!hasKnownFields() || condition == null || actions == null) {
        null
    } else {
        ruleOf(condition, actions)?.storedAs(text("phase"))
    }
}

/** Whether this rule has only fields this version knows, its optional ones with values it can read. */
private fun JsonObject.hasKnownFields(): Boolean =
    keys.all { it in RULE_KEYS } &&
        typed("stop", JsonObject::bool) &&
        typed("builtIn", JsonObject::builtInSlot) &&
        typed("phase", JsonObject::text)

private fun JsonObject.ruleOf(
    condition: Condition,
    actions: List<RuleAction>,
): MailRule? {
    val id = text("id")
    val rev = long("rev")
    val order = text("order")
    return if (id == null || rev == null || order == null) {
        null
    } else {
        MailRule(id, rev, order, condition, actions, builtInSlot("builtIn"), stop = bool("stop") ?: false)
    }
}

private fun JsonObject.builtInSlot(key: String): BuiltInSlot? = text(key)?.let { BuiltInSlot.entries.wired(it) }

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
    val id = text("id")
    val rev = long("rev")
    val deleted = text("on")?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    return if (id == null || rev == null || deleted == null) null else Tombstone(id, rev, deleted)
}

private val RULE_KEYS = setOf("id", "rev", "order", "phase", "builtIn", "stop", "when", "then")

private val ROOT_KEYS = setOf("zone", "sieve", "rules", "deleted")
