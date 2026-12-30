package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipValue
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegment
import com.otusfoss.mail.core.text.sizeText
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.HeaderOperator
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.TextOperator

/** One line per condition. */
fun FolderRule.chipLines(): List<RuleChipLine> = conditions.map { it.chipLine() }

/** A condition as a rule chip, such as "Subject" with dim "contains " and bright "“Invoice”". */
fun RuleCondition.chipLine(): RuleChipLine =
    chipParts().let {
        it.copy(value = RuleChipValue(it.value.segments.merged()))
    }

private fun RuleCondition.chipParts(): RuleChipLine =
    when (this) {
        is RuleCondition.Address -> addressChip()
        is RuleCondition.Text -> textChip()
        is RuleCondition.Header -> headerChip()
        is RuleCondition.MailingList -> mailingListChip()
        is RuleCondition.Size -> sizeChip()
        is RuleCondition.When -> whenChip()
        is RuleCondition.Spam -> spamChip()
    }

private fun RuleCondition.MailingList.mailingListChip(): RuleChipLine =
    line("List", negation("isn't ") + bright(listId))

private fun RuleCondition.Address.addressChip(): RuleChipLine {
    val notWord = if (field == AddressField.From) "isn't from " else "isn't "
    val value =
        when (match) {
            is AddressMatch.Exact -> bright(match.address)
            is AddressMatch.Domain -> bright("@" + match.domain)
            is AddressMatch.LocalPart -> bright(match.local + "@") + dim(" any domain")
        }
    return line(field.name, negation(notWord) + value)
}

private fun RuleCondition.Text.textChip(): RuleChipLine {
    val words =
        when (operator) {
            TextOperator.Contains -> if (negated) "doesn't contain " else "contains "
            TextOperator.StartsWith -> if (negated) "doesn't start with " else "starts with "
            TextOperator.Matches -> if (negated) "doesn't match " else "matches "
        }
    val quoted = if (operator == TextOperator.Matches) wildcards(value) else bright(value)
    return line(field.name, dim(words) + bright(OPEN_QUOTE) + quoted + bright(CLOSE_QUOTE))
}

private fun RuleCondition.Header.headerChip(): RuleChipLine {
    val words =
        when (operator) {
            HeaderOperator.Is -> if (negated) " isn't " else " is "
            HeaderOperator.Contains -> if (negated) " doesn't contain " else " contains "
        }
    return line("Header", bright(name) + dim(words) + bright(value))
}

private fun RuleCondition.Size.sizeChip(): RuleChipLine =
    line("Size", dim(if (over) "over " else "under ") + bright(sizeText(bytes)))

private fun RuleCondition.Spam.spamChip(): RuleChipLine =
    line("Spam", bright("Likely spam") + dim(" · score $minScore+"))

/** The words before the value when [RuleCondition.negated], dim. */
private fun RuleCondition.negation(words: String): List<RuleSegment> = if (negated) dim(words) else emptyList()

private const val OPEN_QUOTE = "“"
private const val CLOSE_QUOTE = "”"
