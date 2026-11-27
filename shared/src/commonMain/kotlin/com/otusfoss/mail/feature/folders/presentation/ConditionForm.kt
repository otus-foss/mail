package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.ParsedPattern
import com.otusfoss.mail.feature.folders.domain.PatternProblem
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.parseRulePattern

/** What a condition checks, as the condition sheet's chips offer it. */
enum class ConditionKind(
    val label: String,
) {
    From("From"),
    To("To"),
    Cc("Cc"),
    Subject("Subject"),
    Header("Header"),
    MailingList("Mailing list"),
    Body("Body"),
    AttachmentName("File name"),
    AttachmentType("File type"),
    Size("Size"),
    InFolder("In folder"),
    KnownSender("Someone I know"),
    ;

    /** Kinds whose value is text matched by one of [MatchKind]. */
    val matchesText: Boolean get() = this in TEXT_KINDS
}

/** The condition sheet's fields; [condition] is what they say, or null while incomplete. */
data class ConditionForm(
    val kind: ConditionKind = ConditionKind.From,
    val value: String = "",
    val header: String = "",
    val match: MatchKind = MatchKind.Contains,
    val negated: Boolean = false,
    val over: Boolean = true,
    val folderId: String? = null,
) {
    val condition: Condition?
        get() = positive()?.let { if (negated) Condition.Not(it) else it }

    /** Why a regex cannot be used, worded for the user; null for any other text. */
    val patternProblem: String?
        get() =
            (parseRulePattern(value) as? ParsedPattern.Invalid)
                ?.takeIf { kind.matchesText && match == MatchKind.Regex && value.isNotEmpty() }
                ?.problem
                ?.text()

    private fun positive(): Condition? {
        val text = value.trim()
        val textMatch = TextMatch(match, text).takeIf { text.isNotEmpty() && patternProblem == null }
        return when (kind) {
            ConditionKind.From -> {
                address(AddressField.From, text)
            }

            ConditionKind.To -> {
                address(AddressField.To, text)
            }

            ConditionKind.Cc -> {
                address(AddressField.Cc, text)
            }

            ConditionKind.Subject -> {
                textMatch?.let { Condition.Header("subject", it) }
            }

            ConditionKind.Header -> {
                textMatch?.takeIf { header.isNotBlank() }?.let {
                    Condition.Header(
                        header.trim(),
                        it,
                    )
                }
            }

            ConditionKind.MailingList -> {
                text.ifEmpty { null }?.let { Condition.MailingList(it) }
            }

            ConditionKind.Body -> {
                textMatch?.let { Condition.Body(it) }
            }

            ConditionKind.AttachmentName -> {
                textMatch?.let { Condition.Attachment(name = it) }
            }

            ConditionKind.AttachmentType -> {
                textMatch?.let { Condition.Attachment(type = it) }
            }

            ConditionKind.Size -> {
                text.toLongOrNull()?.takeIf { it > 0 }?.let { Condition.Size(over, it * KB) }
            }

            ConditionKind.InFolder -> {
                folderId?.let { Condition.InFolder(it) }
            }

            ConditionKind.KnownSender -> {
                Condition.KnownSender
            }
        }
    }

    companion object {
        /** The form showing [condition]; a new form for conditions the sheet does not edit. */
        fun of(condition: Condition?): ConditionForm =
            when (condition) {
                is Condition.Not -> {
                    of(condition.condition).copy(negated = true)
                }

                is Condition.Address -> {
                    ConditionForm(condition.field.kind, condition.match.typed)
                }

                is Condition.Header -> {
                    if (condition.name.equals("subject", true)) {
                        ConditionForm(ConditionKind.Subject, condition.match.value, match = condition.match.kind)
                    } else {
                        ConditionForm(ConditionKind.Header, condition.match.value, condition.name, condition.match.kind)
                    }
                }

                is Condition.MailingList -> {
                    ConditionForm(ConditionKind.MailingList, condition.listId)
                }

                is Condition.Body -> {
                    ConditionForm(ConditionKind.Body, condition.match.value, match = condition.match.kind)
                }

                is Condition.Attachment -> {
                    attachment(condition)
                }

                is Condition.Size -> {
                    ConditionForm(ConditionKind.Size, (condition.bytes / KB).toString(), over = condition.over)
                }

                is Condition.InFolder -> {
                    ConditionForm(ConditionKind.InFolder, folderId = condition.folderId)
                }

                Condition.KnownSender -> {
                    ConditionForm(ConditionKind.KnownSender)
                }

                else -> {
                    ConditionForm()
                }
            }

        private fun attachment(condition: Condition.Attachment): ConditionForm {
            val name = condition.name
            val type = condition.type
            return when {
                name != null -> ConditionForm(ConditionKind.AttachmentName, name.value, match = name.kind)
                type != null -> ConditionForm(ConditionKind.AttachmentType, type.value, match = type.kind)
                else -> ConditionForm(ConditionKind.AttachmentName)
            }
        }
    }
}

/** "jana@x.org" is one address, "@x.org" everyone at a domain, and "billing@" that name at any domain. */
private fun address(
    field: AddressField,
    text: String,
): Condition.Address? {
    val match =
        when {
            text.startsWith("@") && text.length > 1 -> AddressMatch.Domain(text.drop(1))
            text.endsWith("@") && text.length > 1 -> AddressMatch.LocalPart(text.dropLast(1))
            text.count { it == '@' } == 1 && !text.startsWith("@") && !text.endsWith("@") -> AddressMatch.Exact(text)
            else -> null
        }
    return match?.let { Condition.Address(field, it) }
}

private val AddressMatch.typed: String
    get() =
        when (this) {
            is AddressMatch.Exact -> address
            is AddressMatch.Domain -> "@$domain"
            is AddressMatch.LocalPart -> "$local@"
        }

private val AddressField.kind: ConditionKind
    get() =
        when (this) {
            AddressField.From -> ConditionKind.From
            AddressField.To -> ConditionKind.To
            AddressField.Cc -> ConditionKind.Cc
        }

private fun PatternProblem.text(): String =
    when (reason) {
        PatternProblem.Reason.Empty -> "An empty choice matches everything."
        PatternProblem.Reason.Unsupported -> "This regex feature isn't supported."
        PatternProblem.Reason.Unbalanced -> "A bracket or parenthesis isn't closed."
        PatternProblem.Reason.BadRange -> "A range in brackets runs backwards or is incomplete."
        PatternProblem.Reason.BadRepeat -> "A repeat like * or {2,3} is in the wrong place."
        PatternProblem.Reason.TooLarge -> "This pattern is too large."
        PatternProblem.Reason.Trailing -> "There's an extra closing parenthesis."
    }

private val TEXT_KINDS =
    setOf(
        ConditionKind.Subject,
        ConditionKind.Header,
        ConditionKind.Body,
        ConditionKind.AttachmentName,
        ConditionKind.AttachmentType,
    )

private const val KB = 1024L
