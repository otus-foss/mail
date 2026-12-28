package com.otusfoss.mail.core.relations.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.isUsableAddress
import com.otusfoss.mail.core.messages.domain.isVerified

/** UTF-16 offsets in the displayed, unquoted plain text. Never apply to a different body. */
internal data class FactSpan(
    val messageId: String,
    val range: IntRange,
    val value: String,
)

internal data class FactChange(
    val field: FactField,
    val old: FactSpan,
    val replacement: FactSpan,
    val evidence: String,
)

internal enum class FactField { Departure, Meeting, Gate, Room }

/** This pair must already belong to one complete server conversation. */
internal fun changedFacts(
    earlier: MailMessage,
    original: String,
    later: MailMessage,
    update: String,
): List<FactChange> {
    if (!earlier.canBeCorrectedBy(later) || !original.usable() || !update.usable()) return emptyList()
    val evidence = update.trim()
    return formats.mapNotNull { it.change(earlier.id, original, later.id, update, evidence) }
}

private fun MailMessage.canBeCorrectedBy(other: MailMessage): Boolean =
    id != other.id && location.accountId.isNotBlank() && location.accountId == other.location.accountId &&
        received < other.received && sender.isVerified && other.sender.isVerified &&
        sender.address.isUsableAddress() && !sender.brandDomain.isNullOrBlank() &&
        sender.address.equals(other.sender.address, ignoreCase = true) &&
        !attributes.draft && !other.attributes.draft &&
        messageIds.singleOrNull()?.let { it.isNotBlank() && it == other.references.lastOrNull() } == true

internal const val MAX_FACT_TEXT = 16_000

private fun String.usable(): Boolean =
    length in 1..MAX_FACT_TEXT && none { it in '\u202a'..'\u202e' || it in '\u2066'..'\u2069' }

private const val TIME = "(?:[01][0-9]|2[0-3]):[0-5][0-9]"
private const val PLACE = "[A-Z]?[0-9]{1,3}[A-Z]?"

// An explicit before/after statement binds a correction to one field. A repeated value
// or an extra qualification is ambiguous, so the original stays untouched.
private class Format(
    private val field: FactField,
    name: String,
    value: String,
    connector: String,
    change: String,
    to: String,
    suffix: String = "",
) {
    private val old = Regex("(?:$name)(?:$connector)($value)[.]?", RegexOption.IGNORE_CASE)
    private val correction = Regex("(?:$name)(?:$change)($value)$to($value)$suffix[.]?", RegexOption.IGNORE_CASE)

    fun change(
        oldId: String,
        original: String,
        newId: String,
        update: String,
        evidence: String,
    ): FactChange? {
        val match = correction.matchEntire(evidence) ?: return null
        val before = match.groupValues[1]
        val after = match.groupValues[2]
        val line = original.lines().map { it.trim() }.singleOrNull { old.matches(it) }
        val previous = line?.let { old.matchEntire(it) }?.groupValues?.get(1)
        val start = original.indexOf(before)
        val unique = start >= 0 && start == original.lastIndexOf(before)
        val end = update.indexOf(evidence) + checkNotNull(match.groups[2]).range.first
        return if (previous == before && !before.equals(after, ignoreCase = true) && unique) {
            FactChange(
                field,
                FactSpan(oldId, start until start + before.length, before),
                FactSpan(newId, end until end + after.length, after),
                evidence,
            )
        } else {
            null
        }
    }
}

private val formats =
    listOf(
        Format(
            FactField.Departure,
            "Departure(?: time)?|Your flight",
            TIME,
            ": | is at | departs at ",
            " (?:has been rescheduled|has changed|changed|moved) from ",
            " to ",
        ),
        Format(
            FactField.Meeting,
            "(?:The |Your )?Meeting(?: time)?",
            TIME,
            ": | is at | at ",
            " (?:has been rescheduled|has changed|changed|moved) from ",
            " to ",
        ),
        Format(FactField.Gate, "Gate", PLACE, ": | ", " (?:has changed|changed|moved) from ", " to "),
        Format(FactField.Room, "Room", PLACE, ": | ", " (?:has changed|changed|moved) from ", " to "),
        Format(FactField.Departure, "Abflug", TIME, ": | um ", " wurde von ", " auf ", " verschoben"),
        Format(FactField.Meeting, "(?:Das )?Treffen", TIME, ": | um | ist um ", " wurde von ", " auf ", " verschoben"),
        Format(FactField.Room, "Raum", PLACE, ": | ", " geändert von ", " auf "),
        Format(FactField.Gate, "Gate", PLACE, ": | ", " geändert von ", " auf "),
        Format(FactField.Departure, "(?:Le )?départ", TIME, " : | à ", " est passé de ", " à "),
        Format(FactField.Meeting, "(?:La )?réunion", TIME, " : | à ", " est passée de ", " à "),
        Format(FactField.Gate, "Porte", PLACE, " : | ", " modifiée de ", " à "),
        Format(FactField.Room, "Salle", PLACE, " : | ", " modifiée de ", " à "),
        Format(FactField.Departure, "(?:La )?partenza", TIME, ": | alle ", " spostata dalle ", " alle "),
        Format(FactField.Meeting, "(?:La )?riunione", TIME, ": | alle ", " spostata dalle ", " alle "),
        Format(FactField.Gate, "Gate", PLACE, ": | ", " cambiato da ", " a "),
        Format(FactField.Room, "Sala", PLACE, ": | ", " cambiata da ", " a "),
    )
