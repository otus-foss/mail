package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleProblem
import com.otusfoss.mail.feature.folders.domain.newRuleId
import com.otusfoss.mail.feature.folders.domain.nextOrder
import com.otusfoss.mail.feature.folders.domain.orderKey

/** Where a rule runs, for its tag in the list; rules run on the server unless tagged, so [Server] has none. */
enum class RuleSite(
    val label: String?,
) {
    Server(null),
    Phone("On this phone"),
    Both("Server and phone"),
}

/** Where this rule runs: the server for mail actions and markers, the phone for alerts. */
val MailRule.site: RuleSite?
    get() =
        when {
            hasServerPart && hasPhoneActions -> RuleSite.Both
            hasServerPart -> RuleSite.Server
            hasPhoneActions -> RuleSite.Phone
            else -> null
        }

/**
 * Where a condition sits in a [RuleDraft]: at [index] at the top, or inside the group at [group];
 * -1 for either means a new one at the end.
 */
data class ConditionAt(
    val index: Int,
    val group: Int? = null,
)

/**
 * A rule as the Rules page edits it: conditions, all or any of them, and its actions. Each
 * condition is a test, possibly negated, or a group of tests with its own all or any, so a rule
 * can say "from Ada or Grace, and subject contains invoice". [base] is the rule being edited, or
 * null for a new one.
 */
data class RuleDraft(
    val conditions: List<Condition> = emptyList(),
    val actions: List<RuleAction> = emptyList(),
    val any: Boolean = false,
    val base: MailRule? = null,
) {
    val condition: Condition?
        get() = conditions.mapNotNull { it.simplified() }.joined(any)

    /** The condition at [at], or null for a new one. */
    fun conditionAt(at: ConditionAt): Condition? =
        if (at.group == null) {
            conditions.getOrNull(at.index)?.takeUnless { it.parts != null }
        } else {
            conditions.getOrNull(at.group)?.parts?.getOrNull(at.index)
        }

    /** The draft with [condition] at [at]; a new group takes the other of all or any, as groups usually do. */
    fun with(
        at: ConditionAt,
        condition: Condition,
    ): RuleDraft =
        when (at.group) {
            null -> copy(conditions = conditions.replacedAt(at.index, condition))
            -1 -> copy(conditions = conditions + group(!any, listOf(condition)))
            else -> inGroup(at.group) { it.replacedAt(at.index, condition) }
        }

    /** The draft without the condition at [at]; a group left empty goes too. */
    fun without(at: ConditionAt): RuleDraft =
        if (at.group == null) {
            copy(conditions = conditions.removedAt(at.index))
        } else {
            inGroup(at.group) { it.removedAt(at.index) }
        }

    /** The draft with the group at [index] matching any of its conditions, or all of them. */
    fun withGroupAny(
        index: Int,
        any: Boolean,
    ): RuleDraft = inGroup(index, any) { it }

    private fun inGroup(
        index: Int,
        any: Boolean? = null,
        change: (List<Condition>) -> List<Condition>,
    ): RuleDraft =
        copy(
            conditions =
                conditions
                    .mapIndexed { at, old ->
                        if (at == index) group(any ?: (old is Condition.AnyOf), change(old.parts.orEmpty())) else old
                    }.filterNot { it.parts?.isEmpty() == true },
        )

    /** Where the rule runs, for the tag the list shows; null while it has no action. */
    val runsOn: RuleSite? get() = condition?.let { MailRule("draft", 0, "0", it, actions).site }

    /** The rule to save after [others], or null while the draft is incomplete or has problems. */
    fun toRule(others: List<MailRule>): MailRule? {
        val condition = condition ?: return null
        val rule =
            MailRule(
                id = base?.id ?: newRuleId(),
                rev = (base?.rev ?: 0) + 1,
                order = base?.order ?: orderKey(others.nextOrder()),
                condition = condition,
                actions = actions,
            )
        return rule.takeIf { it.problems.isEmpty() }
    }

    /** Why the draft cannot be saved yet, worded for the user; null when it can. */
    fun problem(): String? {
        val rule = condition?.let { MailRule("draft", 0, "0", it, actions) }
        return when {
            conditions.isEmpty() -> "Add a condition."
            actions.isEmpty() -> "Add an action."
            else -> rule?.problems?.firstOrNull()?.text()
        }
    }

    /**
     * A warning when [others] and this draft forward more often than the server forwards one
     * mail, [maxForwards] times; null when every forward can run.
     */
    fun forwardNote(
        others: List<MailRule>,
        maxForwards: Int?,
    ): String? {
        val own = actions.count { it is RuleAction.Forward }
        val forwards = own + others.sumOf { rule -> rule.actions.count { it is RuleAction.Forward } }
        return when {
            maxForwards == null || own == 0 || forwards <= maxForwards -> null

            maxForwards == 0 -> "Your server doesn't forward mail."

            else -> "Your server forwards a mail ${times(
                maxForwards,
            )} at most. When more forwards match, the rest are skipped."
        }
    }

    companion object {
        /**
         * The draft for [rule], or null when the page cannot edit it: groups inside groups, or a
         * group negated as a whole. The folder page's own rules open there instead.
         */
        fun of(rule: MailRule): RuleDraft? {
            val (any, parts) =
                when (val condition = rule.condition) {
                    is Condition.AllOf -> false to condition.conditions
                    is Condition.AnyOf -> true to condition.conditions
                    else -> false to listOf(condition)
                }
            val editable = parts.all { it.isTest || it.parts?.all { part -> part.isTest } == true }
            return if (editable) RuleDraft(parts, rule.actions, any, rule) else null
        }
    }
}

/** The tests in a group, or null for a single test. */
val Condition.parts: List<Condition>?
    get() =
        when (this) {
            is Condition.AllOf -> conditions
            is Condition.AnyOf -> conditions
            else -> null
        }

/** A single test, possibly negated, as the condition sheet edits it. */
private val Condition.isTest: Boolean
    get() = this is Condition.Leaf || (this is Condition.Not && condition is Condition.Leaf)

private fun group(
    any: Boolean,
    parts: List<Condition>,
): Condition = if (any) Condition.AnyOf(parts) else Condition.AllOf(parts)

/** A group as the rule saves it: none when empty, its test alone when it holds one. */
private fun Condition.simplified(): Condition? = parts?.let { it.joined(this is Condition.AnyOf) } ?: this

private fun List<Condition>.joined(any: Boolean): Condition? =
    when (size) {
        0 -> null
        1 -> single()
        else -> group(any, this)
    }

/** The list with [item] at [index], or added at the end for -1. */
internal fun <T> List<T>.replacedAt(
    index: Int,
    item: T,
): List<T> = if (index < 0) this + item else mapIndexed { at, old -> if (at == index) item else old }

internal fun <T> List<T>.removedAt(index: Int): List<T> = filterIndexed { at, _ -> at != index }

private fun times(count: Int): String = if (count == 1) "once" else "$count times"

private fun RuleProblem.text(): String =
    when (this) {
        RuleProblem.NoActions -> {
            "Add an action."
        }

        is RuleProblem.NotIn -> {
            "Your server can't check ${ConditionForm.of(leaf).kind.label}. Pick another condition."
        }

        RuleProblem.TooDeep -> {
            "This rule nests too deeply."
        }

        RuleProblem.StopOnArrival -> {
            "A rule the server runs can't stop the rules after it."
        }

        RuleProblem.EmptyCondition -> {
            "Finish the empty condition."
        }

        RuleProblem.TwoDestinations -> {
            "A rule can file mail into one place."
        }

        is RuleProblem.BadKeyword -> {
            "A label can't have spaces or start with a backslash."
        }
    }
