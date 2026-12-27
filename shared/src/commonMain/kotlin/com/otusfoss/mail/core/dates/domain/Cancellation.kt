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
        if ((sentences.map { it.words } + title).none(::saysBookedAnew)) return cancellations(title, sentences)
    }
    return emptyList()
}

private fun cancellations(
    title: String,
    sentences: List<Said>,
): List<Cancellation> {
    val heading = datedSentences(title)
    val apart = cancelsAPart(sentences + heading)
    val said =
        (if (apart) sentences.ofTheWhole() else sentences).filter {
            saysCalledOff(it.words) && (namesWhatIsBooked(it.words) || saysItsStateIsOff(it.words))
        } +
            heading.filter { !apart && saysInASubject(it.words) }
    return said
        .filter { cancels(it.words) }
        .map {
            val whole = WHOLE_BOOKING.containsMatchIn(it.words) && !ONE_WAY.containsMatchIn(it.words)
            Cancellation(whole, it.days.map { day -> day.date })
        }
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

/** "Cancelled because a passenger is ill" names the passenger as the reason, not as what is off. */
private fun keepsAPart(sentence: String): Boolean =
    cancels(sentence) && PART.containsMatchIn(REASON.replace(sentence, " "))

/** Whether one of the [sentences] cancels a part of the booking, such as a seat, which leaves the others standing. */
internal fun cancelsAPart(sentences: List<Said>): Boolean =
    sentences
        .map { it.words }
        .distinct()
        .any(::keepsAPart)

/** Those that count beside such a part: what names the reader's visit itself. A subject may only sum up the part. */
internal fun List<Said>.ofTheWhole(): List<Said> =
    filter { THE_READERS_OWN.containsMatchIn(it.words) && !keepsAPart(it.words) }

/** Whether [sentence] says that something else was booked instead, and not that nothing was. */
private fun saysBookedAnew(sentence: String): Boolean {
    val found =
        BOOKED_ANEW.findAll(sentence) +
            // "A replacement date will be announced" has booked nothing.
            REPLACEMENT.findAll(sentence).filter { BOOKED.containsMatchIn(sentence) }
    return found.any { !sentence.negates(it.range) } && !OFFER.containsMatchIn(sentence)
}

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
        """(?<![\p{L}])(?:rebooked|umgebucht|your new (?:flight|train|booking)|""" +
            """neue[rn]? (?:flug|zug|termin|buchung)|nouveau vol|nouveau train|nuovo volo|nuovo treno|""" +
            """reprotege|riprotett[oa])(?![\p{L}])""",
    )
private val REPLACEMENT = Regex("""(?<![\p{L}])(?:replacement|ersatz(?:flug|zug|termin))(?![\p{L}])""")

private val BOOKED =
    foldedRegex(
        """(?<![\p{L}])(?:booked|reserved|confirmed|arranged|put you|gebucht|reserviert|bestätigt|réservée?|""" +
            """confirmée?|prenotat[oa]|confermat[oa])(?![\p{L}])""",
    )

private val REASON = foldedRegex("""(?<![\p{L}])(?:because|weil|parce qu[e']|perché|poiché)[^,;]*""")

private val OFFER =
    foldedRegex(
        """(?<![\p{L}])(?:can|$MAY_VERB|if|können|kannst|falls|wenn|pouvez|peux|puoi|puo|potete|se)(?![\p{L}])""",
    )
