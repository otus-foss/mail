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

private fun cancellations(
    title: String,
    sentences: List<Said>,
): List<Cancellation> {
    val said =
        sentences.filter { saysCalledOff(it.words) && namesWhatIsBooked(it.words) } +
            datedSentences(title).filter { saysInASubject(it.words) }
    return said
        .filter { cancels(it.words) }
        .map {
            val whole = WHOLE_BOOKING.containsMatchIn(it.words) && !ONE_WAY.containsMatchIn(it.words)
            Cancellation(whole, it.days.map { day -> day.date })
        }
}

/** A sentence and the days written in it, read as the finder reads them. */
internal class Said(
    val words: String,
    val days: List<NamedDay>,
)

/** A day in a sentence, with the words that [lead] to it and the [clause] between commas around it. */
internal class NamedDay(
    val date: WrittenDate,
    val lead: String,
    val clause: String,
)

internal fun datedSentences(text: String): List<Said> =
    dateLines(text).flatMap { line ->
        val days = line.dates.groupBy { line.sentenceText(it.range).trim() }
        line.sentences().map { sentence -> Said(sentence, days[sentence].orEmpty().map(line::named)) }
    }

private fun DateLine.named(date: WrittenDate): NamedDay {
    val around = sentence(date.range)
    val before = folded.substring(around.first, date.range.first)
    val after = folded.substring(date.range.last + 1, maxOf(date.range.last + 1, around.last + 1))
    val opening = before.split(CLAUSE_END).last()
    val clause = opening + folded.substring(date.range) + after.split(CLAUSE_END).first()
    return NamedDay(date, before.takeLast(LEAD), clause)
}

private const val LEAD = 30
private val CLAUSE_END = Regex("""[,;] | (?:but|aber|mais|ma) """)

/** How a subject says that something is cancelled, and is no rule about cancelling. */
internal fun saysInASubject(title: String): Boolean =
    TITLE.containsMatchIn(title) && !isHouseRule(title) && !DENIED.containsMatchIn(title)

/** Whether no word about calling off stands anywhere, which spares reading sentence by sentence. */
internal fun saysNothingOff(
    title: String,
    texts: List<String>,
): Boolean = !mayCallOff(title) && texts.none { mayCallOff(it.folded()) }

private fun cancels(sentence: String): Boolean = CANCEL.containsMatchIn(sentence) || saysDoesNotHappen(sentence)

internal fun keepsAPart(sentence: String): Boolean = cancels(sentence) && PART.containsMatchIn(sentence)

/** Whether [sentence] says that only a part was cancelled, or that something else was booked instead. */
private fun keepsSomething(sentence: String): Boolean =
    keepsAPart(sentence) ||
        (BOOKED_ANEW.containsMatchIn(sentence) && !OFFER.containsMatchIn(sentence))

internal fun namesWhatIsBooked(sentence: String): Boolean =
    WHOLE_BOOKING.containsMatchIn(sentence) || ONE_BOOKED.containsMatchIn(sentence) || ALONE.matches(sentence)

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

/** A leg of a trip that has two. */
internal val ONE_WAY =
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
