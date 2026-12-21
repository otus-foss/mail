package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.MatchKind

/**
 * The ways this form's kind can test its value, each as the form that does it and followed by its
 * opposite. A size has Over and Under instead of opposites, and lists a saved negated one as it is.
 */
val ConditionForm.tests: List<ConditionForm>
    get() =
        when {
            kind.matchesText -> MatchKind.entries.flatMap { copy(match = it).withOpposite() }
            kind == ConditionKind.Size -> sizeTests + listOfNotNull(takeIf { negated })
            else -> withOpposite()
        }

/** How the form's test reads between its kind and its value, such as "Doesn't contain". */
val ConditionForm.testLabel: String
    get() =
        when {
            kind.matchesText -> if (negated) match.opposite else match.label
            kind == ConditionKind.Size -> sizeLabel
            kind == ConditionKind.KnownSender -> if (negated) "Not in my contacts" else "In my contacts"
            else -> if (negated) MatchKind.Is.opposite else MatchKind.Is.label
        }

/** What each way of matching text does, for the help tip. */
val MatchKind.help: String
    get() =
        when (this) {
            MatchKind.Contains -> {
                "Contains: the text appears anywhere. Case doesn't matter."
            }

            MatchKind.Is -> {
                "Is: the whole value is exactly this text."
            }

            MatchKind.StartsWith -> {
                "Starts with: the value begins with this text."
            }

            MatchKind.Wildcard -> {
                "Matches pattern: * stands for any text and ? for one character, across the whole value."
            }

            MatchKind.Regex -> {
                "Matches regex: a regular expression found anywhere in the value. Works: . [abc] [a-z] \\d \\s " +
                    "\\w * + ? {2,5} | ( ) ^ \$. Not supported: lazy repeats, lookaround, backreferences, and \\b."
            }
        }

private fun ConditionForm.withOpposite() = listOf(copy(negated = false), copy(negated = true))

private val ConditionForm.sizeTests: List<ConditionForm>
    get() = listOf(true, false).map { copy(over = it, negated = false) }

private val ConditionForm.sizeLabel: String
    get() =
        when {
            negated -> if (over) "Not over" else "Not under"
            else -> if (over) "Over" else "Under"
        }

private val MatchKind.label: String
    get() =
        when (this) {
            MatchKind.Contains -> "Contains"
            MatchKind.Is -> "Is"
            MatchKind.StartsWith -> "Starts with"
            MatchKind.Wildcard -> "Matches pattern"
            MatchKind.Regex -> "Matches regex"
        }

private val MatchKind.opposite: String
    get() =
        when (this) {
            MatchKind.Contains -> "Doesn't contain"
            MatchKind.Is -> "Isn't"
            MatchKind.StartsWith -> "Doesn't start with"
            MatchKind.Wildcard -> "Doesn't match pattern"
            MatchKind.Regex -> "Doesn't match regex"
        }
