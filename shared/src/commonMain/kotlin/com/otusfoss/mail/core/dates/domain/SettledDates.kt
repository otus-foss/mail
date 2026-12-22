package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate

/*
 * What a whole mail is about. It may tell that something is settled for the reader, or invite them,
 * and name the day in a sentence that says neither: "On commence le mardi 14 septembre à 18h00".
 */

/**
 * The one day of a mail that carries a time of day, when the mail says that the reader has a place,
 * a table or an invitation. Its own sentence or label must have nothing against it.
 */
internal fun settledDates(
    lines: List<DateLine>,
    context: SourceContext,
): List<Mention> {
    val timed = lines.flatMap { line -> line.timedDays(context) }
    val oneDay =
        timed
            .map { it.days }
            .distinct()
            .size == 1
    if (!oneDay || !tellsOfSomethingSettled(lines, context)) return emptyList()
    return timed.mapNotNull { it.mention(context) }
}

/** A day still to come that a time stands beside, on its line. */
private class TimedDay(
    val line: DateLine,
    val date: WrittenDate,
    val time: VisitTime,
    val days: Set<LocalDate>,
) {
    fun mention(context: SourceContext): Mention? {
        val around = line.sentence(date.range)
        val said = line.folded.substring(around)
        val standing =
            !line.isDocumentDate(date) &&
                !speaksAgainst(line.around(date, time, around)) &&
                !isSomebodyElses(said, line.text.substring(around))
        val cue = Cue(DateKind.Event, date.range, time = time.value)
        return if (standing) line.mention(date, cue, follows = false, context) else null
    }
}

private fun DateLine.timedDays(context: SourceContext): List<TimedDay> =
    dates.mapNotNull { date ->
        val days = possibleDays(date, context.arrived, DateKind.Event)?.filter { it >= context.arrived }?.toSet()
        val time = days?.takeIf { it.isNotEmpty() }?.let { timeBeside(date, sentence(date.range)) }
        time?.let { TimedDay(this, date, it, days) }
    }

/**
 * Whether the subject or a sentence states that the reader has it or is invited. A newsletter, a
 * sign-in, a parcel, a support case and a request say nothing of the kind, whatever else they say.
 */
private fun tellsOfSomethingSettled(
    lines: List<DateLine>,
    context: SourceContext,
): Boolean {
    val folded = lines.map { it.folded }
    val other =
        context.words.advert ||
            OTHER_MAIL.containsMatchIn(context.subject) ||
            folded.any { NEVER_SETTLED.containsMatchIn(it) }
    val ordered = !context.words.ticketed && speaksOfParcels("${context.subject} ${folded.joinToString(" ")}")
    if (other || ordered) return false
    return SETTLED_SUBJECT.containsMatchIn(context.subject) || lines.any(::statesItIsSettled)
}

private fun statesItIsSettled(line: DateLine): Boolean =
    line.sentences().any { sentence ->
        SETTLED_FOR_READER.containsMatchIn(sentence) &&
            !sentence.endsWith('?') &&
            !SUPPOSED.containsMatchIn(sentence) &&
            !OFFERED.containsMatchIn(sentence) &&
            nothingIsOff(sentence)
    }

private val SETTLED_SUBJECT =
    Regex(
        """(?<![\p{L}])(?:booking|booked|reservation|reserved|registration|registered|confirmed|confirmation|""" +
            """invitation|invited|your (?:e-?)?(?:tickets|seats|place|table)|\p{L}{0,16}bestatig|bestatigt|""" +
            """\p{L}{0,12}anmeldung|angemeldet|\p{L}{0,12}buchung|gebucht|\p{L}{0,8}reservierung|einladung|""" +
            """(?:deine|ihre|eure) (?:tickets|platze|karten)|inscription|inscrite?|confirmee?|""" +
            """vos (?:billets|places)|""" +
            """prenotazione|iscrizione|confermat[oa]|conferma|invito|i (?:tuoi|suoi) (?:biglietti|posti))""",
    )

private val SETTLED_FOR_READER =
    Regex(
        """(?<![\p{L}])(?:""" +
            // English
            """your (?:\p{L}{1,14} )?(?:booking|reservation|place|seats?|table|tickets|appointment|""" +
            """registration|spot)|""" +
            """you(?:'re| are| have been|'ve been) (?:all )?(?:booked|registered|confirmed|signed up|invited|""" +
            """down for|on the (?:list|guest list))|you(?:'ve| have) (?:booked|registered|signed up|got a)|""" +
            """we(?:'ve| have) (?:booked|registered|reserved|entered|put|signed|saved|added) (?:you|your)|""" +
            """(?:look|looking) forward to (?:seeing|welcoming|having) you|come to (?:our|my) |""" +
            // German
            """(?:ihre?|deine?|eure?) (?:\p{L}{0,12}buchung|\p{L}{0,12}reservierung|\p{L}{0,12}anmeldung|""" +
            """platze?|tickets|karten|\p{L}{0,16}termin)|(?:sie sind|du bist|ihr seid) (?:\p{L}{1,12} )?""" +
            """(?:angemeldet|eingeladen|dabei|eingetragen|vorgemerkt|gebucht|eingeplant)|""" +
            """wir (?:haben|freuen uns)[^.!?]{0,60}?(?:eingetragen|vorgemerkt|reserviert|angemeldet|gebucht|""" +
            """eingeplant|auf (?:sie|dich|euch|ihren|deinen|euren|ihr kommen|dein kommen))|""" +
            """laden (?:wir )?(?:sie|dich|euch)|""" +
            // French
            """(?:votre|ton|ta|vos) (?:\p{L}{1,14} )?(?:reservation|inscription|places?|table|billets?|""" +
            """rendez-vous)|""" +
            """(?:vous etes|tu es) (?:bien )?(?:inscrite?s?|invitee?s?|conviee?s?|attendue?s?)|""" +
            """au plaisir de vous (?:accueillir|voir)|nous (?:vous )?(?:attendons|avons (?:inscrit|reserve))|""" +
            // Italian
            """(?:la|il|le) (?:tua|sua|tue|sue|tuo|suo) (?:prenotazione|iscrizione|posto|posti|tavolo|biglietti|""" +
            """appuntamento)|(?:sei|siete) (?:iscritt|invitat|prenotat)\p{L}|(?:ti|la|vi) aspettiamo|""" +
            """(?:l'|la |ti |vi )?abbiamo (?:prenotat|registrat|iscritt|inserit|segnat)\p{L}""" +
            """)""",
    )

private val SUPPOSED =
    Regex("""(?<![\p{L}])(?:if|unless|once|when|falls|wenn|sobald|si|se|des que|quando|appena)(?![\p{L}])""")

/** "Book your table" names what the reader could have, not what they have. */
private val OFFERED =
    Regex(
        """(?<![\p{L}])(?:(?:book|reserve|secure|claim|get|grab|choose|pick) (?:your|a|an|now)|register|sign up|""" +
            """(?:buchen|sichern|reservieren|wahlen) sie|(?:sichere|buche|reserviere) (?:dir|dein)|""" +
            """reservez|choisissez|prenot(?:a|ate|i) (?:il|la|ora|subito))(?![\p{L}])""",
    )

/** Subjects that confirm something else than a visit. */
private val OTHER_MAIL =
    Regex(
        """(?<![\p{L}])(?:order|payment|invoice|delivery|parcel|shipment|bestellung|zahlung|lieferung|""" +
            """\p{L}{0,16}rechnung|commande|paiement|facture|livraison|ordine|pagamento|consegna|fattura|""" +
            """password|passwort|account|konto|compte|sign-?in|log-?in|support|transcript|chat|survey|feedback)""",
    )

/** Words that only a newsletter, a support case or an open request has. */
private val NEVER_SETTLED =
    Regex(
        """(?<![\p{L}])(?:unsubscribe|abbestellen|newsletter|desinscri|disiscri|annulla l'iscrizione|""" +
            """(?:ticket|case) ?(?:#|no\.|number)|waiting ?list|wait ?list|warteliste|liste d'attente|""" +
            """lista d'attesa)""",
    )
