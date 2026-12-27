package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex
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
    val beside = lines.indices.flatMap { lines.timedDays(it, context) }
    val timed = beside.ifEmpty { lines.daysAtTheNamedTime(context) }
    val oneDay =
        timed
            .map { it.days }
            .distinct()
            .size == 1
    val series = listOfNotNull(seriesStart(lines, context))
    val stays =
        if (timed.isEmpty()) {
            (lines.stays(context) + writtenStays(lines, context) + listedSessions(lines, context))
                .distinctBy { it.days }
        } else {
            emptyList()
        }
    val one = series.isNotEmpty() || oneDay || stays.size == 1
    if (!one || !tellsOfSomethingSettled(lines, context)) return emptyList()
    return series.ifEmpty { timed.mapNotNull { it.mention(context) }.ifEmpty { stays } }
}

/** "I have put you down: Friday 19 February to Sunday 21 February": the day a stay begins. */
private fun List<DateLine>.stays(context: SourceContext): List<Mention> =
    zipWithNext().mapNotNull { (above, line) ->
        val (first, last) = line.dates.takeIf { it.size == 2 } ?: return@mapNotNull null
        val opens = WEEKDAY_BEFORE.matches(line.folded.substring(0, first.range.first))
        val joined = TO_A_DAY.matches(line.folded.substring(first.range.last + 1, last.range.first))
        val cue = Cue(DateKind.Event, first.range)
        line.takeIf { opens && joined && statesItIsSettled(above) }?.mention(first, cue, follows = false, context)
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
            BlockWords.alertOpening.containsMatchIn(context.words.opening) ||
            folded.any { NEVER_SETTLED.containsMatchIn(NOT_ON_THE_LIST.replace(it, " ")) }
    val admits = context.words.ticketed || context.words.seated
    val ordered = !admits && speaksOfParcels("${context.subject} ${folded.joinToString(" ")}")
    if (other || ordered) return false
    val subject = SETTLED_SUBJECT.containsMatchIn(context.subject) && !OFFERED.containsMatchIn(context.subject)
    // A numbered seat is the reader's.
    return (subject || context.words.seated || lines.any { statesItIsSettled(it) || confirmsAStay(it) }) &&
        lines.none { OFFERED.containsMatchIn(it.folded) }
}

private fun statesItIsSettled(line: DateLine): Boolean =
    line.sentences().any { sentence ->
        (SETTLED_FOR_READER.containsMatchIn(sentence) || gatheringIn(sentence) != null) &&
            !sentence.endsWith('?') &&
            !SUPPOSED.containsMatchIn(sentence) &&
            !OFFERED.containsMatchIn(sentence) &&
            !ASIDE.containsMatchIn(sentence) &&
            nothingIsOff(withoutWhatNotToBring(sentence))
    }

private val SETTLED_SUBJECT =
    foldedRegex(
        """(?<![\p{L}])(?:booking|booked|reservation|reserved|registration|registered|confirmed|confirmation|""" +
            """appointment (?:card|reminder)|termin(?:karte|erinnerung|zettel)|""" +
            """(?:carte|rappel) de (?:votre )?rendez-vous|promemoria (?:dell')?appuntamento|""" +
            """invitation|invited|your (?:e-?)?(?:tickets|seats|place|table)|\p{L}{0,16}bestätig|bestätigt|""" +
            """\p{L}{0,12}anmeldung|angemeldet|$GERMAN_BOOKING|gebucht|einladung|""" +
            """(?:deine|ihre|eure) (?:tickets|plätze|karten)|inscription|inscrite?|confirmee?|""" +
            """(?:vos|votre) (?:e-)?(?:billets?|places?)|""" +
            """prenotazione|iscrizione|confermat[oa]|conferma|invito|i (?:tuoi|suoi) (?:biglietti|posti))""",
    )

/** "You've got a message" books nothing. */
private const val GOT_BOOKED =
    """(?:booking|reservation|appointment|interview|consultation|viewing|place|seats?|table|tickets?|spot|""" +
        """slot|class|lesson|session|visit)"""

private val SETTLED_FOR_READER =
    foldedRegex(
        """(?<![\p{L}])(?:""" +
            // English
            """your (?:\p{L}{1,14} )?(?:booking|reservation|place|seats?|table|tickets|appointment|""" +
            """registration|spot)|""" +
            """you(?:'re| are| have been|'ve been) (?:all |now |already )?(?:booked|registered|enrolled|confirmed|""" +
            """signed up|invited|""" +
            """down for|on the (?:list|guest list)|in (?:the|our) (?:diary|calendar|book) for)|""" +
            """you(?:'ve| have) (?:booked|registered|signed up|got (?:a|your) (?:\p{L}{1,14} )?$GOT_BOOKED)|""" +
            """you(?:'re| are) (?:in(?=[:,!.])|going(?=[:!.]|$))|""" +
            """we(?:'ve| have) (?:booked|registered|reserved|entered|put|signed|saved|added) (?:you|your)|""" +
            """(?:look|looking) forward to (?:seeing|welcoming|""" +
            """having) you|come to (?:our|my) |booked you (?:on|onto|in)|""" +
            """(?:the (?:place|spot|seat) is yours|off the waiting ?list)|""" +
            """i(?:'ve| have) (?:booked|registered|entered|put|saved|added) (?:you|your)|""" +
            """(?:i|we)(?:'ve| have) got you (?:down|booked|in)|""" +
            """(?:ich habe|habe ich) (?:sie|dich|euch|ihnen|dir)(?![\p{L}])$SAME_SENTENCE{0,60}?(?<![\p{L}])""" +
            """(?:eingetragen|vorgemerkt|reserviert|angemeldet|(?:um)?gebucht)|""" +
            """(?:je (?:vous |t')ai|nous (?:vous|t') ?avons) (?:bien )?(?:inscrit|reserve|note|""" +
            """mis(?= (?:au|le|pour(?: le)?) (?:$NAMED_DAY|\d)))|""" +
            """(?:vi |ti |la |l')(?:ho|abbiamo) (?:segnat|prenotat|iscritt|mess)\p{L}|""" +
            """(?:feiern|celebrate) with (?:you|us)|join us to celebrate|mit (?:euch|dir|ihnen) (?:zu )?feiern|""" +
            """(?:love|like|delighted) (?:for )?you to join us|""" +
            """(?:te|vous) compter parmi nous|feter (?:ca|""" +
            """cela) (?:avec (?:toi|vous))?|festeggiare con (?:voi|te)|""" +
            // German
            """(?:ihre?|deine?|eure?) (?:$GERMAN_BOOKING|\p{L}{0,12}anmeldung|""" +
            """plätze?|tickets|karten|$TERMIN)|(?:sie sind|du bist|ihr seid) (?:\p{L}{1,12} )?""" +
            """(?:angemeldet|eingeladen|dabei|eingetragen|vorgemerkt|gebucht|eingeplant)|""" +
            """wir (?:haben|freuen uns)$SAME_SENTENCE{0,60}?(?:eingetragen|vorgemerkt|reserviert|angemeldet|""" +
            """gebucht|""" +
            """eingeplant|auf (?:sie|dich|euch|ihren|deinen|euren|ihr kommen|dein kommen))|""" +
            """laden (?:wir )?(?:sie|dich|euch)|(?:ich lade|lade ich) (?:sie|dich|euch)|""" +
            """on (?:vous |t')?invite|(?:lovely|great) to have you (?:in|on|with) (?:our|the|us)|""" +
            """(?:i|we)(?:'ve| have)? booked (?:a )?(?:table|court|room|pitch) for """ +
            """(?:the (?:\p{L}{1,10} )?of us|us)|""" +
            """ho preso i biglietti per (?:tutti|noi)|""" +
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

/**
 * "Please note that …" and "also" turn to something beside what the mail is about. The German
 * "also", which means "so", is told apart by the day or the "am" that follows it.
 */
internal val ASIDE =
    foldedRegex(
        """(?<![\p{L}])(?:please note|also(?!:? (?:am|dann|um|\p{L}{0,6}(?:tag|woch|abend))(?![\p{L}]))|""" +
            """next door|bitte beachten|ausserdem|übrigens|veuillez noter|en outre|par ailleurs|inoltre|""" +
            """si prega di notare)(?![\p{L}])""",
    )

/** "Book your table" names what the reader could have, not what they have. */
private val OFFERED =
    Regex(
        """(?<![\p{L}])(?:(?:book|reserve|secure|claim|get|grab|choose|pick) (?:your|a|an|now)|register|sign up|""" +
            """(?:buchen|sichern|reservieren|wahlen) sie|(?:sichere|buche|reserviere) (?:dir|dein)|""" +
            """reservez|choisissez|prenot(?:a|ate|i) (?:il|la|""" +
            """ora|subito)|invited to (?:apply|join|register|book|enter|tender)|""" +
            """(?:place|table|seat|spot)s? (?:is |are )?(?:waiting|awaits?)|place vous attend|platz wartet|""" +
            """posto ti aspetta|weekly news|next issue|this (?:month|week):|diesen monat|ce mois-ci|questo mese|""" +
            """(?<!price )(?:from|ab|des) (?:chf|eur|gbp|€|£) ?\d{1,6})""" +
            """(?![\p{L}])""",
    )

/** Subjects that confirm something else than a visit. */
private val OTHER_MAIL =
    Regex(
        """(?<![\p{L}])(?:payment|invoice|delivery|parcel|shipment|zahlung|lieferung|""" +
            """\p{L}{0,16}rechnung|paiement|facture|livraison|pagamento|consegna|fattura|""" +
            """password|passwort|account|konto|compte|sign-?in|log-?in|support|transcript|chat|survey|feedback)""",
    )

/** "No longer on the waiting list" and "we have a long waiting list" put the reader on none. */
private val NOT_ON_THE_LIST =
    foldedRegex(
        """(?<![\p{L}])(?:(?:no longer on|off) (?:the|our) |we(?:'ve| have)(?: got)? a (?:\p{L}{1,10} )?|""" +
            """nicht mehr auf der |wir haben eine (?:\p{L}{1,10} )?|plus sur (?:la |notre )|""" +
            """nous avons une (?:\p{L}{1,10} )?|non (?:sei|e) piu in |abbiamo una (?:\p{L}{1,10} )?)""" +
            """(?:waiting ?list|wait ?list|warteliste|liste d'attente|lista d'attesa)""",
    )

private val WEEKDAY_BEFORE = Regex("""(?:\p{L}{2,10}\.?,? )?""")
private val TO_A_DAY = Regex(""" ?(?:-|bis|to|au|al|until) (?:\p{L}{2,10}\.?,? )?""")

/** Words that only a support case or an open request has. A list's mail is ruled out by its headers. */
private val NEVER_SETTLED =
    Regex(
        """(?<![\p{L}])(?:(?:ticket|case) ?(?:#|no\.|number)|waiting ?list|wait ?list|warteliste|""" +
            """liste d'attente|lista d'attesa)""",
    )
