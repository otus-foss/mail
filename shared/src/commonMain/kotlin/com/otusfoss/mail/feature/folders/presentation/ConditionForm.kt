package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_attach_file
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_code
import com.otusfoss.core.designsystem.resources.symbol_contacts
import com.otusfoss.core.designsystem.resources.symbol_draft
import com.otusfoss.core.designsystem.resources.symbol_folder
import com.otusfoss.core.designsystem.resources.symbol_group
import com.otusfoss.core.designsystem.resources.symbol_newspaper
import com.otusfoss.core.designsystem.resources.symbol_notes
import com.otusfoss.core.designsystem.resources.symbol_person
import com.otusfoss.core.designsystem.resources.symbol_search
import com.otusfoss.core.designsystem.resources.symbol_send
import com.otusfoss.core.designsystem.resources.symbol_short_text
import com.otusfoss.core.designsystem.resources.symbol_star
import com.otusfoss.core.designsystem.resources.symbol_straighten
import com.otusfoss.core.designsystem.resources.symbol_terminal
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.ParsedPattern
import com.otusfoss.mail.feature.folders.domain.PatternProblem
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.parseRulePattern
import org.jetbrains.compose.resources.DrawableResource

/** What a condition checks, as the condition sheet's chips offer it, with its icon and help. */
enum class ConditionKind(
    val label: String,
    val icon: DrawableResource,
    val help: String,
) {
    From("From", Res.drawable.symbol_person, "The sender. $ADDRESS_HELP"),
    To("To", Res.drawable.symbol_send, "An address in To. $ADDRESS_HELP"),
    Cc("Cc", Res.drawable.symbol_group, "An address in Cc. $ADDRESS_HELP"),
    Subject("Subject", Res.drawable.symbol_short_text, "The subject line."),
    Header("Header", Res.drawable.symbol_code, "Any header by its name, such as X-GitHub-Reason or Precedence."),
    MailingList(
        "Mailing list",
        Res.drawable.symbol_newspaper,
        "Mail from one list, by the ID in its List-Id header, such as releases.github.com.",
    ),
    Body(
        "Body",
        Res.drawable.symbol_notes,
        "The message text. Only mail rules can check it, since the phone often has no body yet.",
    ),
    AttachmentName(
        "File name",
        Res.drawable.symbol_attach_file,
        "An attachment's file name, such as invoice*.pdf with Pattern.",
    ),
    AttachmentType(
        "File type",
        Res.drawable.symbol_draft,
        "An attachment's type, such as application/pdf, or image/* with Pattern.",
    ),
    Size("Size", Res.drawable.symbol_straighten, "Mail over or under a size, attachments included."),
    KnownSender(
        "Someone I know",
        Res.drawable.symbol_contacts,
        "A sender in any of your address books on the server. Only mail rules can check it, and only on " +
            "servers that look up contacts in rules, such as a recent Stalwart. Others refuse the save.",
    ),
    InFolder(
        "In folder",
        Res.drawable.symbol_folder,
        "Mail in a folder after mail rules filed it. Only phone rules can check it, so use it to quiet a folder.",
    ),
    ;

    /** Kinds whose value is text matched by one of [MatchKind]. */
    val matchesText: Boolean get() = this in TEXT_KINDS
}

/** The units a size condition is typed in. */
enum class SizeUnit(
    val label: String,
    val bytes: Long,
) {
    KB("KB", BYTES_PER_KB),
    MB("MB", BYTES_PER_KB * BYTES_PER_KB),
    GB("GB", BYTES_PER_KB * BYTES_PER_KB * BYTES_PER_KB),
    ;

    /** [bytes] in this unit, without a trailing ".0". */
    fun amount(bytes: Long): String = (bytes.toDouble() / this.bytes).toString().removeSuffix(".0")

    companion object {
        /** The largest unit that holds [bytes] as a whole number, so 1048576 reads as 1 MB. */
        fun fitting(bytes: Long): SizeUnit = entries.lastOrNull { bytes >= it.bytes && bytes % it.bytes == 0L } ?: KB
    }
}

/** The icon on each way of matching text. */
val MatchKind.icon: DrawableResource
    get() =
        when (this) {
            MatchKind.Is -> Res.drawable.symbol_check
            MatchKind.Contains -> Res.drawable.symbol_search
            MatchKind.StartsWith -> Res.drawable.symbol_short_text
            MatchKind.Wildcard -> Res.drawable.symbol_star
            MatchKind.Regex -> Res.drawable.symbol_terminal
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
                "Pattern: * stands for any text and ? for one character, across the whole value."
            }

            MatchKind.Regex -> {
                "Regex: a regular expression found anywhere in the value. Works: . [abc] [a-z] \\d \\s \\w * + ? " +
                    "{2,5} | ( ) ^ \$. Not supported: lazy repeats, lookaround, backreferences, and \\b."
            }
        }

private const val ADDRESS_HELP =
    "Type a full address, @example.org for everyone at a domain, or billing@ for that name at any domain."

/** The condition sheet's fields; [condition] is what they say, or null while incomplete. */
data class ConditionForm(
    val kind: ConditionKind = ConditionKind.From,
    val value: String = "",
    val header: String = "",
    val match: MatchKind = MatchKind.Contains,
    val negated: Boolean = false,
    val over: Boolean = true,
    val folderId: String? = null,
    val sizeUnit: SizeUnit = SizeUnit.KB,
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
                text
                    .replace(',', '.')
                    .toDoubleOrNull()
                    ?.takeIf { it > 0 }
                    ?.let { Condition.Size(over, (it * sizeUnit.bytes).toLong()) }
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
                    SizeUnit.fitting(condition.bytes).let { unit ->
                        ConditionForm(
                            ConditionKind.Size,
                            unit.amount(condition.bytes),
                            over = condition.over,
                            sizeUnit = unit,
                        )
                    }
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

private const val BYTES_PER_KB = 1024L
