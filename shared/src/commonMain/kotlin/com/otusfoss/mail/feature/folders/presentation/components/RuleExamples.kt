package com.otusfoss.mail.feature.folders.presentation.components

import com.otusfoss.core.designsystem.shared.feedback.components.InfoExample
import com.otusfoss.mail.feature.folders.presentation.ConditionKind

/** A few values for each condition, with what they match, for its help sheet. */
internal val ConditionKind.examples: List<InfoExample>
    get() =
        when (this) {
            ConditionKind.From -> {
                listOf(
                    InfoExample("jana@example.org", "Mail from Jana"),
                    InfoExample("@github.com", "Mail from anyone at GitHub"),
                    InfoExample("billing@", "Mail from billing at any company"),
                )
            }

            ConditionKind.To -> {
                listOf(
                    InfoExample("me@work.example", "Mail sent to your work address"),
                    InfoExample("@lists.example.org", "Mail sent to any list there"),
                )
            }

            ConditionKind.Cc -> {
                listOf(
                    InfoExample("boss@example.org", "Mail that copies your manager"),
                    InfoExample("@example.org", "Mail that copies anyone there"),
                )
            }

            ConditionKind.Subject -> {
                listOf(
                    InfoExample("invoice", "Contains: any subject with invoice"),
                    InfoExample("[CI] *", "Pattern: subjects that start with [CI]"),
                    InfoExample("Run \\d+ failed", "Regex: Run 42 failed, Run 7 failed"),
                )
            }

            ConditionKind.Header -> {
                listOf(
                    InfoExample("X-GitHub-Reason contains ci_activity", "GitHub Actions results"),
                    InfoExample("Precedence is bulk", "Bulk mail, such as newsletters"),
                )
            }

            ConditionKind.MailingList -> {
                listOf(
                    InfoExample("releases.github.com", "GitHub release notes"),
                    InfoExample("linux-kernel.vger.kernel.org", "A mailing list, by its List-Id"),
                )
            }

            ConditionKind.Body -> {
                listOf(
                    InfoExample("unsubscribe", "Newsletters, by the link in their footer"),
                    InfoExample("Order number", "Order confirmations"),
                )
            }

            ConditionKind.AttachmentName -> {
                listOf(
                    InfoExample("*.pdf", "Pattern: any PDF"),
                    InfoExample("invoice", "Contains: invoice-2026-11.pdf"),
                )
            }

            ConditionKind.AttachmentType -> {
                listOf(
                    InfoExample("application/pdf", "Is: PDF files"),
                    InfoExample("image/*", "Pattern: any image"),
                )
            }

            ConditionKind.Size -> {
                listOf(
                    InfoExample("Over 10 MB", "Mail with large attachments"),
                    InfoExample("Under 5 KB", "Short notifications"),
                )
            }

            ConditionKind.KnownSender -> {
                listOf(
                    InfoExample("Someone I know", "Mail from anyone in your contacts"),
                    InfoExample("Doesn't match", "Mail from people you don't know yet"),
                )
            }

            ConditionKind.InFolder -> {
                listOf(
                    InfoExample("CI", "Mail a rule filed into CI, to quiet its alerts"),
                    InfoExample("Inbox", "Mail still in the Inbox"),
                )
            }
        }

/** A few uses for each action, for its help sheet. */
internal val ActionKind.examples: List<InfoExample>
    get() =
        when (this) {
            ActionKind.FileInto -> {
                listOf(InfoExample("File into CI", "Build results leave the Inbox"))
            }

            ActionKind.AlsoFile -> {
                listOf(InfoExample("Also file into Receipts", "Receipts stay in the Inbox too"))
            }

            ActionKind.MarkRead -> {
                listOf(InfoExample("Mark read", "Mail you keep on record but don't need to read"))
            }

            ActionKind.Flag -> {
                listOf(InfoExample("Flag", "Mail from your manager, to follow up"))
            }

            ActionKind.Label -> {
                listOf(InfoExample("ci", "Adds the keyword ci, which other apps may show as a tag"))
            }

            ActionKind.Forward -> {
                listOf(InfoExample("me@personal.example", "A copy goes to your own address"))
            }

            ActionKind.Spam -> {
                listOf(InfoExample("Spam", "Mail from a sender you never want to see"))
            }

            ActionKind.Notify -> {
                listOf(
                    InfoExample("Quietly", "The alert shows without sound"),
                    InfoExample("Never", "No alert at all"),
                    InfoExample("With priority", "The alert pops up on screen"),
                )
            }
        }
