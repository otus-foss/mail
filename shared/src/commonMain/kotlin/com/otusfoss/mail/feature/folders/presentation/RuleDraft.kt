package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.domain.RuleProblem
import com.otusfoss.mail.feature.folders.domain.nextOrder
import com.otusfoss.mail.feature.folders.domain.orderKey
import kotlin.random.Random

/**
 * A rule as the Rules page edits it: one level of conditions, all or any of them, each possibly
 * negated, and its actions. [base] is the rule being edited, or null for a new one.
 */
data class RuleDraft(
    val conditions: List<Condition> = emptyList(),
    val actions: List<RuleAction> = emptyList(),
    val any: Boolean = false,
    val enabled: Boolean = true,
    val stop: Boolean = false,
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

    /** The phase the actions choose; null while there are none or they mix. */
    val phase: RulePhase? get() = actions.map { it.phase }.distinct().singleOrNull()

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
                stop = stop && phase == RulePhase.Phone,
            )
        return rule.takeIf { it.problems.isEmpty() }
    }

    /** Why the draft cannot be saved yet, worded for the user; null when it can. */
    fun problem(): String? {
        val rule = condition?.let { MailRule("draft", 0, "0", it, actions, stop = stop && phase == RulePhase.Phone) }
        return when {
            conditions.isEmpty() -> "Add a condition."
            actions.isEmpty() -> "Add an action."
            else -> rule?.problems?.firstOrNull()?.text()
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
            return if (flat) RuleDraft(parts, rule.actions, any, rule.enabled, rule.stop, rule) else null
        }
    }
}

private fun RuleProblem.text(): String =
    when (this) {
        RuleProblem.NoActions -> {
            "Add an action."
        }

        RuleProblem.MixedPhases -> {
            "Mail actions and phone actions need separate rules."
        }

        is RuleProblem.NotIn -> {
            if (phase == RulePhase.Phone) {
                "Phone rules can't check this. Use a mail action instead."
            } else {
                "The server can't check this. Use a phone action instead."
            }
        }

        RuleProblem.TooDeep -> {
            "This rule nests too deeply."
        }

        RuleProblem.StopOnArrival -> {
            "Only phone rules can stop the rules after them."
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

private fun newRuleId(): String = "rule-" + Random.nextLong().toULong().toString(ID_RADIX)

private const val ID_RADIX = 36
