package com.otusfoss.mail.feature.folders.domain

/** Where a v3 rule runs: in Sieve when mail arrives, or on the device before mail shows. */
enum class RulePhase { Arrival, Phone }

/** Where a built-in rule sits: [First] before the user's rules, [Last] after them. */
enum class BuiltInSlot { First, Last }

/**
 * One v3 rule, stored as JSON in the Otus block of each account it applies to. Copies share [id];
 * the copy with the highest [rev] wins. [order] sorts rules within their phase. See Core decision
 * 0021.
 */
data class MailRule(
    val id: String,
    val rev: Long,
    val order: String,
    val condition: Condition,
    val actions: List<RuleAction>,
    val enabled: Boolean = true,
    val builtIn: BuiltInSlot? = null,
    /** Ends the phone rules after this one. Sieve's `stop` ends the whole script, so arrival rules have none. */
    val stop: Boolean = false,
) {
    /** The phase the actions share; null when they mix phases or there are none. */
    val phase: RulePhase?
        get() =
            actions
                .map { it.phase }
                .distinct()
                .singleOrNull()

    /** Why this rule cannot be saved; empty when it can. */
    val problems: List<RuleProblem>
        get() =
            buildList {
                val phase = phase
                when {
                    actions.isEmpty() -> {
                        add(RuleProblem.NoActions)
                    }

                    phase == null -> {
                        add(RuleProblem.MixedPhases)
                    }

                    else -> {
                        condition.leaves
                            .filterNot { phase in it.phases }
                            .forEach { add(RuleProblem.NotIn(it, phase)) }
                    }
                }
                if (condition.depth > MAX_CONDITION_DEPTH) add(RuleProblem.TooDeep)
                if (condition.hasEmptyPart()) add(RuleProblem.EmptyCondition)
                if (actions.count { it is RuleAction.FileInto || it == RuleAction.Spam } >
                    1
                ) {
                    add(RuleProblem.TwoDestinations)
                }
                actions
                    .filterIsInstance<RuleAction.Label>()
                    .filterNot { KEYWORD.matches(it.keyword) }
                    .forEach { add(RuleProblem.BadKeyword(it.keyword)) }
                if (stop && phase == RulePhase.Arrival) add(RuleProblem.StopOnArrival)
            }
}

sealed interface RuleProblem {
    data object NoActions : RuleProblem

    /** Arrival and phone actions in one rule; each rule runs in one phase. */
    data object MixedPhases : RuleProblem

    /** A test that cannot run in the rule's phase, such as the body on the phone. */
    data class NotIn(
        val leaf: Condition.Leaf,
        val phase: RulePhase,
    ) : RuleProblem

    data object TooDeep : RuleProblem

    data object StopOnArrival : RuleProblem

    /** A group without conditions, or an attachment test without a type or name. */
    data object EmptyCondition : RuleProblem

    /** More than one folder, or a folder and Spam; only the first could ever run. */
    data object TwoDestinations : RuleProblem

    /** A label that is not one IMAP keyword (RFC 9051, section 9), such as one with a space. */
    data class BadKeyword(
        val keyword: String,
    ) : RuleProblem
}

private fun Condition.hasEmptyPart(): Boolean =
    when (this) {
        is Condition.AllOf -> conditions.isEmpty() || conditions.any { it.hasEmptyPart() }
        is Condition.AnyOf -> conditions.isEmpty() || conditions.any { it.hasEmptyPart() }
        is Condition.Not -> condition.hasEmptyPart()
        is Condition.Attachment -> type == null && name == null
        else -> false
    }

/** IMAP atom characters, without a leading backslash, so a label never sets a system flag. */
private val KEYWORD = Regex("^[A-Za-z0-9\$_.+-][A-Za-z0-9\$_.+-]*$")
