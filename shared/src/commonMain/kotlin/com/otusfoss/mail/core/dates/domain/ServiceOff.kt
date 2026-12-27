package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * What a system writes about a service one travels on: it is withdrawn, suspended, not running or
 * "supprimé". These words say nothing beside another noun, so the noun has to stand with them.
 */

/** Whether the folded [sentence] says that a train, a coach, a flight, a ferry or another service is off. */
internal fun saysTheServiceIsOff(sentence: String): Boolean =
    SERVICE_OFF.containsMatchIn(sentence) &&
        !ON_BOARD.containsMatchIn(sentence) &&
        // "Many trains are off on 8 July" does not say that the reader's is.
        !SOME_OF_THEM.containsMatchIn(sentence) &&
        !OF_A_PHONE.containsMatchIn(sentence) &&
        // "The 10 bus is not running at the moment" is how to get there.
        (ITS_DAY_OR_TIME.containsMatchIn(sentence) || namesTheReaders(sentence))

/** "Your service is suspended", with no day and no time, may be about a phone or an account. */
private fun namesTheReaders(sentence: String): Boolean =
    OF_THE_READERS.containsMatchIn(sentence) && !JUST_A_SERVICE.containsMatchIn(sentence)

/**
 * Whether [text], folded, holds such a sentence. A lift that is "suspended" must not open the mail to
 * the rules for doubt, so a word of the rule's alone is not enough.
 */
internal fun mayTakeAServiceOff(text: String): Boolean =
    SERVICE_STEMS.any { it in text } && text.splitToSequence(A_SENTENCE_END).any(::saysTheServiceIsOff)

/** The dot of "am 18. März" ends none. */
private val A_SENTENCE_END = Regex("""(?<!\d)[.!?]\s|\n""")

private val SERVICE_STEMS =
    listOf("withdrawn", "suspended", "not running", "not run", "entfall", "fallt", "fahrt nicht", "verkehrt") +
        listOf("supprim", "annul", "circule", "soppress", "cancellat", "non circola", "non parte", "effettuat")

private const val TRAVELLED =
    """(?:services?|trains?|coach(?:es)?|bus(?:es)?|flights?|ferr(?:y|ies)|sailings?|crossings?|departures?|""" +
        """connections?|\p{L}{0,12}(?:zug|züge|flug|flüge|fähre|fahrt|fahrten)|busse?|""" +
        """verbindung(?:en)?|abfahrt(?:en)?|""" +
        """ter|tgv|ic|ice|intercity|s-bahn|intercités|vols?|autocars?|""" +
        """(?<=(?:le|ce) )car|départs?|liaisons?|traversées?|tren[oi]|vol[oi]|cors[ae]|traghett[oi]|""" +
        """pullman|partenz[ae]|collegament[oi]|autobus)"""

private const val IS_NOT_RUNNING =
    """(?:withdrawn|suspended|not running|will not run|won't run|entfällt|entfallen|fällt(?=[^.!?]{0,40}? aus\b)|""" +
        """fallen(?=[^.!?]{0,40}? aus\b)|fährt nicht|fahren nicht|verkehrt nicht|verkehren nicht|""" +
        """supprimée?s?|annulée?s?|ne circulera(?: pas| plus)|ne circule(?:nt)? (?:pas|plus)|""" +
        """soppress[oaie]|cancellat[oaie]|annullat[oaie]|non (?:circola|circolerà|parte|partirà)|""" +
        """non (?:sarà|verrà|saranno) effettuat[oaie])"""

private val SERVICE_OFF =
    foldedRegex(
        // A full stop after a number is a day's, as in "am 18. März".
        """(?<![\p{L}])(?:$TRAVELLED(?![\p{L}])(?:[^.!?;]|(?<=\d)\.){0,70}?(?<![\p{L}])$IS_NOT_RUNNING|""" +
            """$IS_NOT_RUNNING(?: [^ .!?;]{1,14}){0,5}? $TRAVELLED)(?![\p{L}])""",
    )

private val SOME_OF_THEM =
    foldedRegex(
        """(?<![\p{L}])(?:many|some|several|a number of|viele|einige|mehrere|zahlreiche|plusieurs|certains|""" +
            """certaines|quelques|alcuni|alcune|diversi|molti|molte)(?![\p{L}])""",
    )

private val ITS_DAY_OR_TIME =
    foldedRegex("""(?<![\p{L}])(?:$NAMED_DAY|\d{1,2}[:.h]\d{2}|\d{1,2}(?:st|nd|rd|th|\.)? $MONTH)(?![\p{L}])""")

/** A word of the reader's. */
private val OF_THE_READERS =
    foldedRegex(
        """(?<![\p{L}])(?:you|your|ihre[mnr]?|votre|vôtre|vos|il suo|la sua|booked|gebucht|réservée?|""" +
            """prenotat[oa])(?![\p{L}])""",
    )

private val JUST_A_SERVICE = foldedRegex("""(?<![\p{L}])your (?:service|connection)(?![\p{L}]| to | from )""")

private val OF_A_PHONE =
    foldedRegex(
        """(?<![\p{L}])(?:(?:mobile|phone|broadband|internet|roaming|data) (?:service|connection)|""" +
            """service (?:mobile|téléphonique|internet))(?![\p{L}])""",
    )

/** What is sold, served or fitted on the way is no service one travels on. */
internal val ON_BOARD =
    foldedRegex(
        """(?<![\p{L}])(?:lift|elevator|aufzug|ascenseur|ascensore|vente|billetterie|verkauf|vendita|""" +
            """restauration|restaurant|catering|refreshments?|food|wi-?fi|trolley|toilets?|bar|""" +
            """bistro|bordbistro|bordrestaurant|ristoro|servizio (?:bar|di ristorazione)|room service|""" +
            """buffet(?: car)?|lounge|sockets?|steckdosen|wlan|air conditioning|klimaanlage|climatisation|""" +
            """speisewagen|voiture[- ]bar|wagon-restaurant|carrozza (?:ristorante|bar)|aria condizionata)""" +
            """(?![\p{L}])""",
    )
