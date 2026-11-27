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
}
