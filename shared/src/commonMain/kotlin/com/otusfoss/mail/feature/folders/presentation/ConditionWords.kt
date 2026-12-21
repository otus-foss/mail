package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipValue
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_all_inbox
import com.otusfoss.core.designsystem.resources.symbol_filter_list
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_report
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.isSubject
import com.otusfoss.mail.feature.folders.presentation.components.kind
import org.jetbrains.compose.resources.DrawableResource

/** A condition as a rule chip, such as "From" with dim "anyone at " and bright "@github.com". */
fun Condition.chipLine(folders: FolderNames): RuleChipLine =
    when (this) {
        is Condition.Not -> negatedLine(folders)
        is Condition.AllOf -> chip("All of", "${conditions.size} conditions")
        is Condition.AnyOf -> chip("Any of", "${conditions.size} conditions")
        is Condition.Leaf -> leafLine(folders)
    }.let { line -> line.copy(icon = line.icon ?: icon) }

/** The line of the condition inside, whose icon it keeps, with its value said the other way round. */
private fun Condition.Not.negatedLine(folders: FolderNames): RuleChipLine =
    condition.chipLine(folders).let { it.copy(value = condition.negatedValue() ?: it.value.negated()) }

private fun Condition.Leaf.leafLine(folders: FolderNames): RuleChipLine =
    when (this) {
        is Condition.Address -> RuleChipLine(field.label, match.segments())
        is Condition.Header -> RuleChipLine(if (isSubject) "Subject" else name, match.segments())
        is Condition.MailingList -> chip("Mailing list", listId)
        is Condition.Body -> RuleChipLine("Body", match.segments())
        is Condition.Attachment -> RuleChipLine("Attachment", attachmentValue())
        is Condition.Size -> RuleChipLine("Size", sizeValue())
        is Condition.When -> chip("Arrives", whenText())
        is Condition.SpamScore -> RuleChipLine("Spam score", words(faint("from "), lit("$minScore")))
        is Condition.InFolder -> chip("In folder", folders.shown(folderId))
        Condition.KnownSender -> chip("From", "someone in my contacts")
        is Condition.InCategory -> chip("Category", path.text)
        is Condition.HasRelevance -> chip("Needs me", relevance.name)
    }

/** The icon at the start of a condition's chip, the condition sheet's where it has one. */
private val Condition.icon: DrawableResource
    get() =
        when (this) {
            is Condition.Address -> field.kind.icon
            is Condition.Header -> kind.icon
            is Condition.MailingList -> ConditionKind.MailingList.icon
            is Condition.Body -> ConditionKind.Body.icon
            is Condition.Attachment -> ConditionKind.AttachmentName.icon
            is Condition.Size -> ConditionKind.Size.icon
            Condition.KnownSender -> ConditionKind.KnownSender.icon
            is Condition.When, is Condition.HasRelevance -> Res.drawable.symbol_schedule
            is Condition.SpamScore -> Res.drawable.symbol_report
            is Condition.InFolder -> Res.drawable.symbol_folder
            is Condition.InCategory -> Res.drawable.symbol_all_inbox
            is Condition.Not, is Condition.AllOf, is Condition.AnyOf -> Res.drawable.symbol_filter_list
        }

private fun Condition.Attachment.attachmentValue(): RuleChipValue =
    RuleChipValue(
        listOfNotNull(
            type?.let { listOf(faint("type ")) + it.segments().segments },
            name?.let { listOf(faint(if (type == null) "named " else " named ")) + it.segments().segments },
        ).flatten(),
    )

private fun Condition.Size.sizeValue(): RuleChipValue =
    words(faint(if (over) "over " else "under "), lit(bytes.sizeText()))

private fun Condition.When.whenText(): String =
    listOfNotNull(
        days
            .sortedBy { it.ordinal }
            .joinToString(", ") { day ->
                day.name
                    .take(DAY_LETTERS)
                    .lowercase()
                    .replaceFirstChar(Char::uppercase)
            }.ifEmpty { null },
        range?.let { "${if (outside) "outside " else ""}${it.start} to ${it.end}" },
    ).joinToString(" ").ifEmpty { "Any time" }

private fun Long.sizeText(): String =
    when {
        this >= MB -> "${this / MB} MB"
        this >= KB -> "${this / KB} KB"
        else -> "$this bytes"
    }

/** How a negated condition reads where plain "not" in front would be clumsy, such as "doesn't contain". */
private fun Condition.negatedValue(): RuleChipValue? =
    when (this) {
        Condition.KnownSender -> words(lit("someone not in my contacts"))
        is Condition.Header -> match.segments(negated = true)
        is Condition.Body -> match.segments(negated = true)
        else -> null
    }

private fun RuleChipValue.negated(): RuleChipValue = RuleChipValue(listOf(faint("not ")) + segments)

private const val DAY_LETTERS = 3
private const val KB = 1024L
private const val MB = KB * KB
