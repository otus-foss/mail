package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded

/** One place where a mail says that something it books was cancelled. */
internal class Cancellation(
    /** Whether it speaks of the booking, and not of one flight, ticket or show. */
    val whole: Boolean,
    /** The days its sentence names. */
    val days: List<WrittenDate>,
)

/**
 * What [subject] and [texts] say was cancelled, for a mail whose booking data does not say so. Only
 * a word for cancelled, or for not taking place, counts: a moved booking's data holds the new time.
 * A house rule silences nothing, and neither does one ticket, seat or passenger of several, or a
 * booking made anew.
 */
internal fun saysCancelled(
    subject: String,
    texts: List<String>,
): List<Cancellation> {
    val title = subject.partRead().folded()
    if (!saysNothingOff(title, texts)) {
        val sentences = texts.flatMap(::datedSentences)
        if ((sentences.map { it.words } + title).none(::keepsSomething)) return cancellations(title, sentences)
    }
    return emptyList()
}

/** Whether no word about calling off stands anywhere, which spares reading sentence by sentence. */
private fun saysNothingOff(
    title: String,
    texts: List<String>,
): Boolean = !mayCallOff(title) && texts.none { mayCallOff(it.folded()) }

private fun cancellations(
    title: String,
    sentences: List<Said>,
): List<Cancellation> {
    val said =
        sentences.filter { saysCalledOff(it.words) && namesWhatIsBooked(it.words) } +
            listOf(Said(title, writtenDates(title, title))).filter {
                TITLE.containsMatchIn(it.words) && !isHouseRule(it.words)
            }
    return said
        .filter { cancels(it.words) && !NOT_CANCELLED.containsMatchIn(it.words) }
        .map {
            val whole = WHOLE_BOOKING.containsMatchIn(it.words) && !ONE_WAY.containsMatchIn(it.words)
            Cancellation(whole, it.days)
        }
}

/**
 * Whether [subject] or [texts] say that a visit or a booking does not happen as it stood: cancelled,
 * moved or "fällt aus". Unlike [saysCancelled] a move counts, since the old day is wrong either way.
 * One part of several says nothing, and neither does one leg of a trip.
 */
internal fun saysVisitOff(
    subject: String,
    texts: List<String>,
): Boolean {
    val title = subject.partRead().folded()
    if (saysNothingOff(title, texts)) return false
    val sentences = texts.flatMap { text -> dateLines(text).flatMap { it.sentences() } } + title
    val said =
        sentences.map(::asDone).filter { saysCalledOff(it) && namesWhatIsBooked(it) } +
            listOf(title).filter { TITLE.containsMatchIn(it) && !isHouseRule(it) }
    return sentences.none(::keepsAPart) &&
        said.any {
            !NOT_CANCELLED.containsMatchIn(it) && !ONE_WAY.containsMatchIn(it) && !PART.containsMatchIn(it)
        }
}

/** A sentence and the days written in it, read as the finder reads them. */
private class Said(
    val words: String,
    val days: List<WrittenDate>,
)

private fun datedSentences(text: String): List<Said> =
    dateLines(text).flatMap { line ->
        val days = line.dates.groupBy { line.sentenceText(it.range).trim() }
        line.sentences().map { Said(it, days[it].orEmpty()) }
    }

/**
 * [sentence] as [saysCalledOff] can read it. It takes the "to cancel" of "we have to cancel your
 * appointment" for what anyone may do, and the dot of "auf den 19. März verschoben" for an end.
 */
private fun asDone(sentence: String): String =
    sentence.replace(WE_MUST_CANCEL, "we have cancelled your").replace(ORDINAL_DOT, "$1 ")

private fun cancels(sentence: String): Boolean = CANCEL.containsMatchIn(sentence) || saysDoesNotHappen(sentence)

private fun keepsAPart(sentence: String): Boolean = cancels(sentence) && PART.containsMatchIn(sentence)

/** Whether [sentence] says that only a part was cancelled, or that something else was booked instead. */
private fun keepsSomething(sentence: String): Boolean =
    keepsAPart(sentence) ||
        (BOOKED_ANEW.containsMatchIn(sentence) && !OFFER.containsMatchIn(sentence))

private fun namesWhatIsBooked(sentence: String): Boolean =
    WHOLE_BOOKING.containsMatchIn(sentence) || ONE_BOOKED.containsMatchIn(sentence) || ALONE.matches(sentence)

private val WE_MUST_CANCEL = Regex("""(?<![\p{L}])we (?:have|had) to cancel your(?![\p{L}])""")
private val ORDINAL_DOT = Regex("""(?<!\d)(\d{1,2})\. """)
private val CANCEL =
    Regex("""cancel|called off|abgesagt|absage|storn(?:ier|obestatigung)|annul|disdett|gestrichen|supprim|soppress""")
private const val CALLED =
    """(?:cancell?ed|abgesagt|storniert|gestrichen|annulee?|supprimee?|annullat[oa]|cancellat[oa]|""" +
        """soppress[oa]|disdett[oa])"""

/** How a subject says so: "Your booking is cancelled", "Stornierungsbestätigung". */
private val TITLE =
    Regex(
        """(?<![\p{L}])(?:$CALLED|cancellation confirm(?:ed|ation)|confirmation of cancellation|""" +
            """storn(?:ierungs|o)bestatigung|bestatigung (?:der|ihrer|deiner) stornierung|""" +
            """confirmation (?:d'|de (?:l'|votre |ton ))annulation|""" +
            """conferma (?:di |dell'|della )?(?:annullamento|cancellazione|disdetta))(?![\p{L}])""",
    )
private val ALONE = Regex("""[^\p{L}]*$CALLED[^\p{L}]*""")
private val NOT_CANCELLED =
    Regex(
        """(?:(?<![\p{L}])(?:not|never|nicht|nie|pas|non)|n't)(?: [\p{L}']{1,14}){0,2} """ +
            """(?:cancel|abgesagt|stornier|gestrichen|annul|disdett|supprim|soppress)""",
    )

/** A leg of a trip that has two. */
private val ONE_WAY =
    Regex(
        """(?<![\p{L}])(?:return|outbound|inbound|connecting|(?:ruck|hin)(?:flug|fahrt|reise)|retour|aller|""" +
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
    Regex("""(?<![\p{L}])(?:can|may|if|konnen|kannst|falls|wenn|pouvez|peux|puoi|puo|potete|se)(?![\p{L}])""")
