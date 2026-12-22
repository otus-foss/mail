package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded

/** How much of what a mail books its words say was cancelled. */
internal enum class Cancellation {
    Nothing,

    /** One flight, ticket or show, which is all of it only when the mail books just one. */
    OneThing,

    /** The booking. */
    Everything,
}

/**
 * What [subject] and [texts] say was cancelled, for a mail whose booking data does not say so. Only
 * a word for cancelled counts: a moved booking's data holds the new time. A house rule silences
 * nothing, and neither does one ticket, seat or passenger of several, or a booking made anew.
 */
internal fun saysCancelled(
    subject: String,
    texts: List<String>,
): Cancellation {
    val title = subject.partRead().folded()
    val sentences = texts.flatMap { text -> dateLines(text).flatMap { it.sentences() } }
    if ((sentences + title).any(::keepsSomething)) return Cancellation.Nothing
    val said =
        sentences.filter { saysCalledOff(it) && namesWhatIsBooked(it) } +
            listOf(title).filter { TITLE.containsMatchIn(it) && !isHouseRule(it) }
    return said
        .filter { CANCEL.containsMatchIn(it) && !NOT_CANCELLED.containsMatchIn(it) }
        .map(::howMuch)
        .maxOrNull() ?: Cancellation.Nothing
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
    val sentences = texts.flatMap { text -> dateLines(text).flatMap { it.sentences() } } + title
    if (sentences.any(::keepsAPart)) return false
    val said =
        sentences.map(::asDone).filter { saysCalledOff(it) && namesWhatIsBooked(it) } +
            listOf(title).filter { TITLE.containsMatchIn(it) && !isHouseRule(it) }
    return said.any {
        !NOT_CANCELLED.containsMatchIn(it) && !ONE_WAY.containsMatchIn(it) && !PART.containsMatchIn(it)
    }
}

/**
 * [sentence] as [saysCalledOff] can read it. It takes the "to cancel" of "we have to cancel your
 * appointment" for what anyone may do, and the dot of "auf den 19. März verschoben" for an end.
 */
private fun asDone(sentence: String): String =
    sentence.replace(WE_MUST_CANCEL, "we have cancelled your").replace(ORDINAL_DOT, "$1 ")

private fun keepsAPart(sentence: String): Boolean = CANCEL.containsMatchIn(sentence) && PART.containsMatchIn(sentence)

private fun howMuch(sentence: String): Cancellation =
    if (WHOLE.containsMatchIn(sentence) && !ONE_WAY.containsMatchIn(sentence)) {
        Cancellation.Everything
    } else {
        Cancellation.OneThing
    }

/** Whether [sentence] says that only a part was cancelled, or that something else was booked instead. */
private fun keepsSomething(sentence: String): Boolean =
    keepsAPart(sentence) ||
        (BOOKED_ANEW.containsMatchIn(sentence) && !OFFER.containsMatchIn(sentence))

private fun namesWhatIsBooked(sentence: String): Boolean =
    WHOLE.containsMatchIn(sentence) || ONE.containsMatchIn(sentence) || ALONE.matches(sentence)

private val WE_MUST_CANCEL = Regex("""(?<![\p{L}])we (?:have|had) to cancel your(?![\p{L}])""")
private val ORDINAL_DOT = Regex("""(?<!\d)(\d{1,2})\. """)
private val CANCEL = Regex("""cancel|called off|abgesagt|absage|storn(?:ier|obestatigung)|annul|disdett""")
private const val CALLED = """(?:cancell?ed|abgesagt|storniert|annulee?|annullat[oa]|cancellat[oa]|disdett[oa])"""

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
            """(?:cancel|abgesagt|stornier|annul|disdett)""",
    )

/** Words for all a mail books, in one or in the plural. */
private val WHOLE =
    Regex(
        """(?<![\p{L}])(?:booking|reservation|trip|journey|itinerary|order|flights|trains|tickets|""" +
            """\p{L}{0,20}(?:buchung|reservierung|reise|fluge|zuge|bestellung)|voyage|commande|vols|billets|""" +
            """prenotazione|viaggio|ordine|voli|biglietti)(?![\p{L}])""",
    )

/** Words for one thing of what a mail may book. */
private val ONE =
    Regex(
        """(?<![\p{L}])(?:flight|train|bus|ferry|crossing|ticket|concert|show|event|performance|screening|table|""" +
            """stay|room|rental|ride|appointment|(?:ruck|hin|anschluss)?(?:flug|zug|fahrt)|tisch|aufenthalt|""" +
            """miet(?:wagen|auto)|\p{L}{0,20}(?:konzert|veranstaltung|vorstellung|zimmer|termin|ticket)|vol|""" +
            """billet|spectacle|sejour|chambre|trajet|traversee|rendez-vous|volo|treno|biglietto|concerto|""" +
            """spettacolo|soggiorno|camera|tavolo|appuntamento)(?![\p{L}])""",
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
