package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipValue
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegment
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegmentStyle
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.presentation.components.kind

val AddressField.label: String
    get() =
        when (this) {
            AddressField.From -> "From"
            AddressField.To -> "To"
            AddressField.Cc -> "Cc"
        }

internal fun AddressMatch.segments(): RuleChipValue =
    when (this) {
        is AddressMatch.Exact -> words(lit(address))
        is AddressMatch.Domain -> words(faint("anyone at "), lit("@$domain"))
        is AddressMatch.LocalPart -> words(lit("$local@"), faint(" any domain"))
    }

internal fun TextMatch.segments(negated: Boolean = false): RuleChipValue =
    RuleChipValue(
        listOf(faint(if (negated) kind.negatedVerb else kind.verb), shownValue()).filterNot { it.text.isEmpty() },
    )

private fun TextMatch.shownValue(): RuleSegment =
    when (kind) {
        MatchKind.Contains, MatchKind.Is, MatchKind.StartsWith -> lit(value)
        MatchKind.Wildcard -> RuleSegment(value, RuleSegmentStyle.Accent)
        MatchKind.Regex -> RuleSegment("/$value/", RuleSegmentStyle.Accent)
    }

private val MatchKind.verb: String
    get() =
        when (this) {
            MatchKind.Contains -> "contains "
            MatchKind.Is -> "is "
            MatchKind.StartsWith -> "starts with "
            MatchKind.Wildcard -> "matches "
            MatchKind.Regex -> "regex "
        }

private val MatchKind.negatedVerb: String
    get() =
        when (this) {
            MatchKind.Contains -> "doesn't contain "
            MatchKind.Is -> "isn't "
            MatchKind.StartsWith -> "doesn't start with "
            MatchKind.Wildcard -> "doesn't match "
            MatchKind.Regex -> "doesn't match regex "
        }
