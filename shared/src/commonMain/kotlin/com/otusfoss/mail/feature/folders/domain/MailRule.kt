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
    /** Whether a mail action, such as filing, makes the server run part of this rule. */
    val hasMailActions: Boolean get() = actions.any { it.phase == RulePhase.Arrival }

    /** Whether a phone action, such as Notify, makes this phone run part of this rule. */
    val hasPhoneActions: Boolean get() = actions.any { it.phase == RulePhase.Phone }

    /**
     * The phone part cannot check a condition itself, such as the body, so the server marks
     * matching mail with [marker] and the phone looks for that keyword instead.
     */
    val phoneUsesMarker: Boolean
        get() = hasPhoneActions && condition.leaves.any { RulePhase.Phone !in it.phases }

    /** Whether the server runs part of this rule: its mail actions, or the marker for its phone part. */
    val hasServerPart: Boolean get() = hasMailActions || phoneUsesMarker

    /** The keyword the server adds to mail this rule matches, for its phone part. */
    val marker: String get() = "\$otus-" + id.filter { it.isLetterOrDigit() || it == '-' }.take(MARKER_LENGTH)

    /**
     * Where the rule is stored as running: [RulePhase.Arrival] when the server runs any part of it,
     * so an older reader keeps its Sieve, else [RulePhase.Phone]; null without actions.
     */
    val phase: RulePhase?
        get() =
            when {
                hasServerPart -> RulePhase.Arrival
                hasPhoneActions -> RulePhase.Phone
                else -> null
            }

    /** Why this rule cannot be saved; empty when it can. */
    val problems: List<RuleProblem>
        get() =
            buildList {
                if (actions.isEmpty()) add(RuleProblem.NoActions)
                if (hasServerPart) {
                    condition.leaves
                        .filterNot { RulePhase.Arrival in it.phases }
                        .forEach { add(RuleProblem.NotIn(it, RulePhase.Arrival)) }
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
                if (stop && hasServerPart) add(RuleProblem.StopOnArrival)
            }
}

sealed interface RuleProblem {
    data object NoActions : RuleProblem

    /** A test the server cannot run, though the rule needs the server for it, such as In folder. */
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
private const val MARKER_LENGTH = 40

private val KEYWORD = Regex("^[A-Za-z0-9\$_.+-][A-Za-z0-9\$_.+-]*$")
