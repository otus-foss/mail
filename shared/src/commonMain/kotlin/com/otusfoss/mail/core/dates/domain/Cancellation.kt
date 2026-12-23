package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/** One place where a mail says that something it books was cancelled. */
internal class Cancellation(
    /** Whether it speaks of the booking, and not of one flight, ticket or show. */
    val whole: Boolean,
    /** The days its sentence names. */
    val days: List<WrittenDate>,
)

/**
 * What [mail] says was cancelled, for a mail whose booking data does not say so. Only
 * a word for cancelled, or for not taking place, counts: a moved booking's data holds the new time.
 * A house rule silences nothing, and neither does one ticket, seat or passenger of several, or a
 * booking made anew.
 */
internal fun saysCancelled(mail: DateMail): List<Cancellation> {
    val title = mail.subject.folded()
    if (!saysNothingOff(title, mail.foldedTexts)) {
        // What stands many times is judged once: none of this asks where a sentence stands.
        val sentences =
            mail.bodies
                .flatten()
                .said()
                .distinctBy { it.words }
        if ((sentences.map { it.words } + title).none(::keepsSomething)) return cancellations(title, sentences)
    }
    return emptyList()
}

private fun cancellations(
    title: String,
    sentences: List<Said>,
): List<Cancellation> {
    val said =
        sentences.filter {
            saysCalledOff(it.words) && (namesWhatIsBooked(it.words) || saysItsStateIsOff(it.words))
        } +
            datedSentences(title).filter { saysInASubject(it.words) }
    return said
        .filter { cancels(it.words) }
        .map {
            val whole = WHOLE_BOOKING.containsMatchIn(it.words) && !ONE_WAY.containsMatchIn(it.words)
            Cancellation(whole, it.days.map { day -> day.date })
        }
}

/**
 * Whether one of the [sentences] of a line asks for another day and it or the one before says why:
 * "Dr Hill has fallen ill. Please call us to arrange another day." Without a reason it stands on
 * every confirmation, for a reader who cannot come.
 */
internal fun saysNeedsNewDay(sentences: List<String>): Boolean =
    sentences.indices.any { index ->
        val asked = sentences[index]
        ANOTHER_DAY.containsMatchIn(asked) &&
            !asked.isSupposed() &&
            // "To arrange another day, call us" is for a reader who cannot come.
            !FOR_A_PURPOSE.containsMatchIn(asked) &&
            !asked.endsWith('?') &&
            !DENIED.containsMatchIn(asked) &&
            sentences.subList(maxOf(0, index - 1), index + 1).any { REASON.containsMatchIn(it) && !it.isSupposed() }
    }

internal val NO_CLASS =
    wholeWords(
        listOf("there (?:is|will be) no (?:class|lesson|course|session|training)(?! fee| charge)") +
            listOf("there's no (?:class|lesson|course|session|training)(?! fee| charge)") +
            listOf("no (?:class|classes|lesson|lessons|session|training) (?:on )?$NAMED_DAY") +
            listOf("(?:es gibt|findet) (?:[^ .]{1,20} ){0,2}kein(?:en)? (?:kurs|training|unterricht)") +
            listOf("il n'y (?:a|aura) pas de cours", "non (?:c'è|ci sarà) (?:lezione|corso)"),
    )

internal val OWN_NEWS =
    Regex(
        """(?<![\p{L}])(?:our|unser(?:e[mnrs]?)?|notre|(?:la )?nostra|il nostro) (?:[\p{L}-]{1,20} )?""" +
            """\p{L}{0,20}(?:night|evening|quiz|party|market|brunch|open day|tasting|abend|fest|markt|soiree|""" +
            """marche|serata|festa)(?![\p{L}])""",
    )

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

private val REASON =
    wholeWords(
        listOf("unfortunately", "sorry", "afraid", "apologi[sz]e", "ill", "sick", "unwell", "called away", "leider") +
            listOf("krank", "erkrankt", "verhindert", "malheureusement", "désolée?s?", "souffrante?", "malade") +
            listOf("purtroppo", "dispiace", "malat[oa]", "assente") +
            listOf("we (?:need|have) to (?:reschedule|rearrange|postpone|cancel)") +
            listOf("wir müssen (?:den|ihren|deinen) termin (?:verschieben|absagen)") +
            listOf("nous devons (?:reporter|annuler|déplacer)", "dobbiamo (?:rimandare|spostare|annullare)"),
    )

/** How a subject says that something is cancelled, and is no rule about cancelling. */
internal fun saysInASubject(title: String): Boolean = title.statesAny(TITLE) && !DENIED.containsMatchIn(title)

/** Whether no word about calling off stands anywhere, which spares reading sentence by sentence. */
private fun saysNothingOff(
    title: String,
    folded: List<String>,
): Boolean = !mayCallOff(title) && folded.none(::mayCallOff)

private fun cancels(sentence: String): Boolean =
    CANCEL.containsMatchIn(sentence) ||
        IS_OFF.containsMatchIn(sentence) ||
        saysDoesNotHappen(sentence) ||
        saysCannotKeep(sentence)

internal fun keepsAPart(sentence: String): Boolean = cancels(sentence) && PART.containsMatchIn(sentence)

/** Whether [sentence] says that only a part was cancelled, or that something else was booked instead. */
private fun keepsSomething(sentence: String): Boolean =
    keepsAPart(sentence) ||
        (BOOKED_ANEW.containsMatchIn(sentence) && !OFFER.containsMatchIn(sentence))

/** A booked thing, one or all of them, or a word that only a visit has. */
internal fun namesABooking(sentence: String): Boolean =
    ONE_BOOKED.containsMatchIn(sentence) ||
        WHOLE_BOOKING.containsMatchIn(sentence) ||
        VISIT_WORDS.containsMatchIn(sentence) ||
        VISIT_NOUN.containsMatchIn(sentence)

internal fun namesWhatIsBooked(sentence: String): Boolean =
    WHOLE_BOOKING.containsMatchIn(sentence) ||
        ONE_BOOKED.containsMatchIn(sentence) ||
        VISIT_NOUN.containsMatchIn(sentence) ||
        ALONE.matches(sentence)

private val CANCEL =
    foldedRegex(
        """cancel|called off|abgesagt|absage|storn(?:ier|obestätigung)|annul|disdett|gestrichen|supprim|soppress|""" +
            """abzusag|ausfallen|entfallen|gelöscht|disdir|diary|calendar""",
    )

/** The thing done, as a past participle, in the four languages. */
internal const val CALLED =
    """(?:cancell?ed|abgesagt|storniert|gestrichen|annulliert|annulee?|supprimee?|annullat[oa]|cancellat[oa]|""" +
        """soppress[oa]|disdett[oa])"""

/** How a subject says so: "Your booking is cancelled", "Stornierungsbestätigung". */
private val TITLE =
    foldedRegex(
        """(?<![\p{L}])(?:$CALLED|absage|cancellation confirm(?:ed|ation)|confirmation of cancellation|""" +
            """storn(?:ierungs|o)bestätigung|bestätigung (?:der|ihrer|deiner) stornierung|""" +
            """confirmation (?:d'|de (?:l'|votre |ton ))annulation|""" +
            """conferma (?:di |dell'|della )?(?:annullamento|cancellazione|disdetta))(?![\p{L}])""",
    )
private val ALONE = Regex("""[^\p{L}]*$CALLED[^\p{L}]*""")

/** A leg of a trip that has two. */
internal val ONE_WAY =
    foldedRegex(
        """(?<![\p{L}])(?:return|outbound|inbound|connecting|(?:rück|hin)(?:flug|fahrt|reise)|retour|aller|""" +
            """ritorno|andata)(?![\p{L}])""",
    )

private val PART =
    Regex(
        """(?<![\p{L}])(?:(?:one|two|three|\d{1,2}) of (?:your|the|our)|passenger|seat|leg|part of|""" +
            """(?:eines?|einer|eins) (?:ihrer|ihres|deiner|deines)|passagier|sitzplatz|platz|teilstrecke|""" +
            """(?:l'un|l'une|un|une) de (?:vos|tes)|passager|siege|uno (?:dei|degli)|una delle|passeggero|""" +
            """posto)(?![\p{L}])""",
    )
private val BOOKED_ANEW =
    Regex(
        """(?<![\p{L}])(?:rebooked|umgebucht|replacement|ersatz(?:flug|zug|termin)|""" +
            """your new (?:flight|train|booking)|""" +
            """neue[rn]? (?:flug|zug|termin|buchung)|nouveau vol|nouveau train|nuovo volo|nuovo treno|""" +
            """reprotege|riprotett[oa])(?![\p{L}])""",
    )
private val OFFER =
    foldedRegex(
        """(?<![\p{L}])(?:can|$MAY_VERB|if|können|kannst|falls|wenn|pouvez|peux|puoi|puo|potete|se)(?![\p{L}])""",
    )
