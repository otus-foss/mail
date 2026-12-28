package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether one of the [sentences] of a line asks for another day and it or the one before says why:
 * "Dr Hill has fallen ill. Please call us to arrange another day." Without a reason it stands on
 * every confirmation, for a reader who cannot come.
 */
internal fun saysNeedsNewDay(sentences: List<String>): Boolean =
    sentences.indices.any { index ->
        asksToArrangeAnotherDay(sentences[index]) &&
            sentences.subList(maxOf(0, index - 1), index + 1).any(::givesAReason)
    }

/** "Unfortunately, missed appointments are charged" is a rule for anyone and no news of this visit. */
private fun givesAReason(sentence: String): Boolean =
    REASON.containsMatchIn(sentence) && !sentence.isSupposed() && !ATTENDANCE_RULE.containsMatchIn(sentence)

internal fun asksToArrangeAnotherDay(sentence: String): Boolean =
    ANOTHER_DAY.containsMatchIn(sentence) &&
        !sentence.isSupposed() &&
        // "To arrange another day, call us" is for a reader who cannot come.
        !FOR_A_PURPOSE.containsMatchIn(sentence) &&
        !sentence.endsWith('?') &&
        !DENIED.containsMatchIn(sentence)

private val FOR_A_PURPOSE = Regex("""^(?:to|um|pour|per)(?![\p{L}])""")

private val ANOTHER_DAY =
    wholeWords(
        listOf(
            "(?:arrange|find|agree|fix|book|pick|choose) (?:another|a new|an alternative|a different) " +
                "(?:day|date|time|appointment|slot)",
        ) +
            listOf("(?:neuen|anderen) (?:termin|tag)", "(?:une )?(?:autre|nouvelle) date") +
            listOf("(?:un'altra|una nuova) data", "nuovo appuntamento", "reprendre (?:un )?rendez-vous") +
            listOf("(?:call|phone|ring|contact|email) us to (?:rearrange|reschedule|rebook)"),
    )

private val ATTENDANCE_RULE =
    wholeWords(
        listOf("missed (?:appointments|sessions|lessons)", "no[- ]?shows?", "late cancell?ations?") +
            listOf("versäumte[nr]? (?:termine|sitzungen|stunden)", "termine, die nicht") +
            listOf("absences(?: non excusées)? (?:sont|seront) facturées", "rendez-vous (?:manqués|non honorés)") +
            listOf("appuntamenti (?:persi|mancati|non disdetti)", "assenze (?:vengono|saranno|sono) addebitate"),
    )

private val REASON =
    wholeWords(
        listOf("unfortunately", "sorry", "afraid", "apologi[sz]e", "ill", "sick", "unwell", "called away", "leider") +
            listOf("krank", "erkrankt", "verhindert", "malheureusement", "désolée?s?", "souffrante?", "malade") +
            listOf("purtroppo", "dispiace", "malat[oa]", "assente") +
            listOf("we (?:need|have) to (?:reschedule|rearrange|postpone|cancel)") +
            listOf("wir müssen (?:den|ihren|deinen) termin (?:verschieben|absagen)") +
            listOf("nous devons (?:reporter|annuler|déplacer)", "dobbiamo (?:rimandare|spostare|annullare)"),
    )
