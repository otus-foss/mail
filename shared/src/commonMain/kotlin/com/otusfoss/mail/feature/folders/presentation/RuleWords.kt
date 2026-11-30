package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.mail.folders.components.RuleChipLine
import com.otusfoss.core.designsystem.mail.folders.components.RuleChipValue
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegment
import com.otusfoss.core.designsystem.mail.folders.components.RuleSegmentStyle
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_all_inbox
import com.otusfoss.core.designsystem.resources.symbol_filter_alt
import com.otusfoss.core.designsystem.resources.symbol_filter_list
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_notifications_off
import com.otusfoss.core.designsystem.resources.symbol_report
import com.otusfoss.core.designsystem.resources.symbol_schedule
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.CategoryPath
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.presentation.components.kind
import org.jetbrains.compose.resources.DrawableResource

/** Names the user sees for folders, by id; null for a folder the account no longer has. */
typealias FolderNames = (String) -> String?

/** A condition as a rule chip, such as "From" with dim "anyone at " and bright "@github.com". */
fun Condition.chipLine(folders: FolderNames): RuleChipLine =
    when (this) {
        is Condition.Not -> {
            condition.chipLine(folders).let { line ->
                line.copy(
                    value =
                        condition.negatedValue() ?: line.value.negated(),
                )
            }
        }

        is Condition.AllOf -> {
            RuleChipLine("All of", words(lit("${conditions.size} conditions")))
        }

        is Condition.AnyOf -> {
            RuleChipLine("Any of", words(lit("${conditions.size} conditions")))
        }

        is Condition.Address -> {
            RuleChipLine(field.label, match.segments())
        }

        is Condition.Header -> {
            RuleChipLine(if (name.equals("subject", true)) "Subject" else name, match.segments())
        }

        is Condition.MailingList -> {
            RuleChipLine("Mailing list", words(lit(listId)))
        }

        is Condition.Body -> {
            RuleChipLine("Body", match.segments())
        }

        is Condition.Attachment -> {
            RuleChipLine("Attachment", attachmentValue())
        }

        is Condition.Size -> {
            RuleChipLine("Size", words(faint(if (over) "over " else "under "), lit(bytes.sizeText())))
        }

        is Condition.When -> {
            RuleChipLine("Arrives", words(lit(whenText())))
        }

        is Condition.SpamScore -> {
            RuleChipLine("Spam score", words(faint("from "), lit("$minScore")))
        }

        is Condition.InFolder -> {
            RuleChipLine("In folder", words(lit(folders(folderId) ?: "A deleted folder")))
        }

        Condition.KnownSender -> {
            RuleChipLine("From", words(lit("someone in my contacts")))
        }

        is Condition.InCategory -> {
            RuleChipLine("Category", words(lit(path.text)))
        }

        is Condition.HasRelevance -> {
            RuleChipLine("Needs me", words(lit(relevance.name)))
        }
    }.let { line -> line.copy(icon = line.icon ?: icon) }

/** An action as a rule chip, such as "File into" with bright "CI". */
fun RuleAction.chipLine(folders: FolderNames): RuleChipLine =
    when (this) {
        is RuleAction.FileInto -> RuleChipLine("File into", words(lit(folders(folderId) ?: "A deleted folder")))
        is RuleAction.AlsoFile -> RuleChipLine("Also file into", words(lit(folders(folderId) ?: "A deleted folder")))
        RuleAction.Spam -> RuleChipLine("Move to Spam", words())
        RuleAction.MarkRead -> RuleChipLine("Mark read", words())
        RuleAction.Flag -> RuleChipLine("Flag", words())
        is RuleAction.Label -> RuleChipLine("Label", words(lit(keyword)))
        is RuleAction.Forward -> RuleChipLine("Forward to", words(lit(address)))
        is RuleAction.Notify -> RuleChipLine("Notify", words(lit(level.label)))
        is RuleAction.PutInCategory -> RuleChipLine("Category", words(lit(path.text)))
        is RuleAction.RelevantFor.Lasting -> RuleChipLine("Needs me for", words(lit(duration.toString())))
        is RuleAction.RelevantFor.UntilField -> RuleChipLine("Needs me until", words(lit(field)))
        is RuleAction.Extract -> RuleChipLine("Show only", words(lit(pattern)))
        RuleAction.MuteThread -> RuleChipLine("Mute conversation", words())
    }.copy(icon = icon)

/** The icon an action's chip shows in place of its label. */
private val RuleAction.icon: DrawableResource
    get() =
        kind?.icon ?: when (this) {
            RuleAction.Spam -> Res.drawable.symbol_report
            is RuleAction.Notify -> Res.drawable.symbol_notifications
            is RuleAction.PutInCategory -> Res.drawable.symbol_all_inbox
            is RuleAction.RelevantFor -> Res.drawable.symbol_schedule
            is RuleAction.Extract -> Res.drawable.symbol_filter_alt
            else -> Res.drawable.symbol_notifications_off
        }

/** The icon a condition's chip shows in place of its label, the condition sheet's where it has one. */
private val Condition.icon: DrawableResource
    get() =
        when (this) {
            is Condition.Address -> {
                field.kind.icon
            }

            is Condition.Header -> {
                if (name.equals(
                        "subject",
                        true,
                    )
                ) {
                    ConditionKind.Subject.icon
                } else {
                    ConditionKind.Header.icon
                }
            }

            is Condition.MailingList -> {
                ConditionKind.MailingList.icon
            }

            is Condition.Body -> {
                ConditionKind.Body.icon
            }

            is Condition.Attachment -> {
                ConditionKind.AttachmentName.icon
            }

            is Condition.Size -> {
                ConditionKind.Size.icon
            }

            Condition.KnownSender -> {
                ConditionKind.KnownSender.icon
            }

            is Condition.When, is Condition.HasRelevance -> {
                Res.drawable.symbol_schedule
            }

            is Condition.SpamScore -> {
                Res.drawable.symbol_report
            }

            is Condition.InFolder -> {
                Res.drawable.symbol_folder
            }

            is Condition.InCategory -> {
                Res.drawable.symbol_all_inbox
            }

            is Condition.Not, is Condition.AllOf, is Condition.AnyOf -> {
                Res.drawable.symbol_filter_list
            }
        }

val NotifyLevel.label: String
    get() =
        when (this) {
            NotifyLevel.Normal -> "Normal"
            NotifyLevel.Quiet -> "Quietly"
            NotifyLevel.Off -> "Never"
            NotifyLevel.Priority -> "With priority"
        }

val AddressField.label: String
    get() =
        when (this) {
            AddressField.From -> "From"
            AddressField.To -> "To"
            AddressField.Cc -> "Cc"
        }

val MatchKind.label: String
    get() =
        when (this) {
            MatchKind.Contains -> "Contains"
            MatchKind.Is -> "Is"
            MatchKind.StartsWith -> "Starts with"
            MatchKind.Wildcard -> "Pattern"
            MatchKind.Regex -> "Regex"
        }

private val CategoryPath.text: String get() = listOfNotNull(group, subgroup).joinToString(" › ")

private fun AddressMatch.segments(): RuleChipValue =
    when (this) {
        is AddressMatch.Exact -> words(lit(address))
        is AddressMatch.Domain -> words(faint("anyone at "), lit("@$domain"))
        is AddressMatch.LocalPart -> words(lit("$local@"), faint(" any domain"))
    }

private fun TextMatch.segments(negated: Boolean = false): RuleChipValue =
    when (kind) {
        MatchKind.Contains -> {
            words(faint(if (negated) "doesn't contain " else ""), lit("\"$value\""))
        }

        MatchKind.Is -> {
            words(faint(if (negated) "isn't " else "is "), lit("\"$value\""))
        }

        MatchKind.StartsWith -> {
            words(faint(if (negated) "doesn't start with " else "starts with "), lit("\"$value\""))
        }

        MatchKind.Wildcard -> {
            words(
                faint(if (negated) "doesn't match " else "matches "),
                RuleSegment(value, RuleSegmentStyle.Accent),
            )
        }

        MatchKind.Regex -> {
            words(
                faint(if (negated) "doesn't match regex " else "regex "),
                RuleSegment("/$value/", RuleSegmentStyle.Accent),
            )
        }
    }.let { value -> RuleChipValue(value.segments.filterNot { it.text.isEmpty() }) }

private fun Condition.Attachment.attachmentValue(): RuleChipValue =
    RuleChipValue(
        listOfNotNull(
            type?.let { listOf(faint("type ")) + it.segments().segments },
            name?.let { listOf(faint(" named ")) + it.segments().segments },
        ).flatten(),
    )

private fun Condition.When.whenText(): String =
    listOfNotNull(
        days
            .sortedBy { it.ordinal }
            .joinToString(", ") { day ->
                day.name
                    .take(3)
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

private fun words(vararg segments: RuleSegment) = RuleChipValue(segments.toList())

private fun faint(text: String) = RuleSegment(text, RuleSegmentStyle.Dim)

private fun lit(text: String) = RuleSegment(text)

private const val KB = 1024L
private const val MB = KB * KB
