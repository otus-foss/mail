package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleProblem
import com.otusfoss.mail.feature.folders.domain.newRuleId
import com.otusfoss.mail.feature.folders.domain.nextOrder
import com.otusfoss.mail.feature.folders.domain.orderKey

/** Where a rule runs, for its tag in the list. */
enum class RuleSite(
    val label: String,
) {
    Server("On server"),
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
 * A rule as the Rules page edits it: one level of conditions, all or any of them, each possibly
 * negated, and its actions. [base] is the rule being edited, or null for a new one.
 */
data class RuleDraft(
    val conditions: List<Condition> = emptyList(),
    val actions: List<RuleAction> = emptyList(),
    val any: Boolean = false,
    val enabled: Boolean = true,
    val base: MailRule? = null,
) {
    val condition: Condition?
        get() =
            when {
                conditions.isEmpty() -> null
                conditions.size == 1 -> conditions.single()
                any -> Condition.AnyOf(conditions)
                else -> Condition.AllOf(conditions)
            }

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
                enabled = enabled,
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
        val own = if (enabled) actions.count { it is RuleAction.Forward } else 0
        val forwards =
            own + others.filter { it.enabled }.sumOf { rule -> rule.actions.count { it is RuleAction.Forward } }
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
         * The draft for [rule], or null when the page cannot edit it: nested groups, or a group
         * negated as a whole. The folder page's own rules open there instead.
         */
        fun of(rule: MailRule): RuleDraft? {
            val (any, parts) =
                when (val condition = rule.condition) {
                    is Condition.AllOf -> false to condition.conditions
                    is Condition.AnyOf -> true to condition.conditions
                    else -> false to listOf(condition)
                }
            val flat = parts.all { it is Condition.Leaf || (it is Condition.Not && it.condition is Condition.Leaf) }
            return if (flat) RuleDraft(parts, rule.actions, any, rule.enabled, rule) else null
        }
    }
}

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
