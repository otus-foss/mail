package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * What is off and leaves the reader's visit: another guest, a colleague or a family who cannot come, a
 * support act or another extra of the evening, something on board, a bus on the way there.
 */

/** Whether the folded [sentence] says only that an extra is off, or that somebody else cannot come. */
internal fun isOffForAnother(sentence: String): Boolean =
    AN_EXTRA_OF_THE_EVENING.containsMatchIn(whatIsOff(sentence)) ||
        // "The buffet car is not running on your train" leaves the train.
        (ON_BOARD.containsMatchIn(sentence) && ABOARD.containsMatchIn(sentence)) ||
        (ANOTHER_CANNOT.containsMatchIn(sentence) && !namesTheReader(sentence))

/**
 * [sentence] without the extra it names only beside the visit: "your concert has been cancelled
 * because the support act is ill" and "the concert and the support act are off" are about the concert.
 */
internal fun whatIsOff(sentence: String): String {
    val news = A_REASON.replace(sentence, "").takeIf(CALLING::containsMatchIn) ?: sentence
    return WITH_THE_SHOW.replace(news, "$1")
}

private val WITH_THE_SHOW =
    foldedRegex(
        """(?<![\p{L}])(concert|gig|show|performance|konzert|vorstellung|spectacle|concerto|spettacolo) """ +
            """(?:and|und|et|e) (?:(?:the|das|die|la|le|il) )?(?:support (?:band|act)|opening act|""" +
            """vorprogramm|vorband|vorgruppe|première partie|gruppo (?:spalla|di apertura))(?![\p{L}])""",
    )

private val A_REASON =
    foldedRegex(
        """(?<![\p{L}])(?:because|as|since|due to|owing to|weil|da|parce que|car|en raison de|perché|""" +
            """poiché|a causa)(?![\p{L}])[^,;:.!?]*""",
    )

private fun namesTheReader(sentence: String): Boolean =
    OF_THE_READER_TOO.containsMatchIn(HEADCOUNT.replace(sentence, ""))

/**
 * Whether the folded [sentences] of a mail speak of the way to the sender, so that a bus or a train
 * that is off in it is not what the reader booked: "allow extra time to get to us".
 */
internal fun tellsTheWayThere(sentences: List<String>): Boolean =
    sentences.any(TO_US::containsMatchIn) ||
        (sentences.any(MORE_TIME::containsMatchIn) && sentences.any(A_LOCAL_LINE::containsMatchIn))

/** Whether the folded [sentence] is of public transport and names no appointment or thing of the reader's. */
internal fun isOfTheWayThere(sentence: String): Boolean =
    (A_LOCAL_LINE.containsMatchIn(sentence) || A_TRAIN.containsMatchIn(sentence)) &&
        !AN_APPOINTMENT.containsMatchIn(sentence)

private val TO_US =
    foldedRegex(
        """(?<![\p{L}])(?:to (?:get|come|travel) (?:to us|here)|to reach us|(?:journey|way|trip) to us|""" +
            """(?:weg|anfahrt) zu uns|um zu uns zu (?:kommen|gelangen)|pour (?:venir(?: chez nous| jusqu'à nous)?|""" +
            """nous rejoindre)|per (?:raggiungerci|venire da noi))(?![\p{L}])""",
    )

private val MORE_TIME =
    foldedRegex(
        """(?<![\p{L}])(?:(?:extra|more) time|(?:leave|set off) (?:a (?:little|bit) )?earlier|mehr zeit|""" +
            """früher (?:los\p{L}{0,8}|aufbrechen)|plus de temps|partez plus tôt|più tempo|partite prima)(?![\p{L}])""",
    )

private val A_LOCAL_LINE =
    foldedRegex(
        """(?<![\p{L}])(?:bus(?:es|se)?|trams?|metro|métro|tube|s-bahn|u-bahn|tramway|autobus|metropolitana)""" +
            """(?![\p{L}])""",
    )

private val A_TRAIN = foldedRegex("""(?<![\p{L}])(?:trains?|zug|züge|treni|treno)(?![\p{L}])""")

private val AN_APPOINTMENT =
    foldedRegex(
        """(?<![\p{L}])(?:appointments?|\p{L}{0,12}termine?|rendez-vous|appuntament[oi]|visit|booking|""" +
            """reservation|buchung|réservation|prenotazione)(?![\p{L}])""",
    )

/** Said of a thing that is on a train or a flight, not of the train. */
private val ABOARD =
    foldedRegex(
        """(?<![\p{L}])(?:on board|aboard|à bord|a bordo|(?:on|in|dans|sul|nel|del) (?:(?:your|the|this|ihrem|""" +
            """dem|diesem|votre|le|ce|suo|vostro|questo) )?(?:\d{1,2}[:.h]\d{2} )?(?:train|service|flight|""" +
            """coach|ferry|zug|flug|treno|volo|traghetto))(?![\p{L}])""",
    )

private val AN_EXTRA_OF_THE_EVENING =
    foldedRegex(
        """(?<![\p{L}])(?:support (?:band|act|slot)|opening act|warm-?up act|meet and greet|book signing|""" +
            """vorband|vorgruppe|vorprogramm|einführung(?:svortrag)?|signierstunde|première partie|""" +
            """(?:séance de )?dédicaces?|gruppo (?:di )?(?:apertura|spalla|supporto)|artista di apertura|""" +
            """firmacopie|bar service|catering|garderobe|cloakroom|vestiaire|guardaroba|""" +
            """(?:kartenvor|abend)verkauf)(?![\p{L}])""",
    )

private const val SORRY =
    """(?:(?:sorry|sadly|unfortunately|leider|schade|purtroppo|malheureusement|désolée?)[,!]? )?"""

/** A name, "Frau Aydin", "the Khans", "I Conti": not "I", "we" or a practitioner, who sees the reader. */
private const val SOMEBODY_NAMED =
    """(?:(?:herrn?|frau|mr\.?|mrs\.?|ms\.?|mme|monsieur|madame|signor[ae]?|sig\.(?:ra)?) \p{L}{2,20}|""" +
        """(?:die )?familie \p{L}{2,20}|the \p{L}{2,20}s|les \p{L}{2,20}|i \p{L}{2,20}|""" +
        """(?!(?:i|we|you|he|she|it|they|ich|wir|du|ihr|sie|es|er|das|die|der|je|nous|tu|vous|on|il|elle|ça|io|""" +
        """noi|the|this|that|our|den|dem|ein|eine|mein|meine|unser|unsere|le|la|il|lo|un|une|my|a|""" +
        """dr|doctor|docteur|""" +
        """dottore?|dottoressa|also|dann|so|and|but|ce|questo)""" +
        """(?![\p{L}]))\p{L}{2,20})"""

/** Nothing is named that they call off, so it is their own coming. */
private const val AND_NO_MORE = """(?= ?(?:[.,;!]|$| (?:on|this|tonight|am|le|il|after all|perché|because)\b))"""

private val ANOTHER_CANNOT =
    foldedRegex(
        """(?:^|[,:] )$SORRY$SOMEBODY_NAMED(?: (?!(?:not|nicht|non)(?![\p{L}]))[\p{L}']{1,14}){0,10}? (?:""" +
            """(?:can't|cannot|won't|can no longer|isn't able to|is unable to|aren't able to) """ +
            """(?:make it|come|be there|join(?: us)?|attend)|""" +
            """(?:has|have)(?: had)? to (?:cancel|pull out|drop out)$AND_NO_MORE|""" +
            """(?:has|have) (?:pulled|dropped) out|""" +
            """(?:kann|können)(?: \p{L}{1,12}){0,3}? nicht (?:kommen|dabei sein|mitkommen)|""" +
            """(?:muss|müssen|musste[n]?)(?: \p{L}{1,12}){0,2}? absagen$AND_NO_MORE|""" +
            """(?:hat|haben)(?: \p{L}{1,12}){0,2}? abgesagt$AND_NO_MORE|""" +
            """(?:ne (?:peut|peuvent|pourra|pourront) (?:pas|plus) venir|se désistent?|""" +
            """(?:doit|doivent|a dû|ont dû) (?:annuler|se désister)$AND_NO_MORE)|""" +
            """(?:non (?:può|possono|potrà|potranno) (?:più )?venire|""" +
            """(?:deve|devono|ha dovuto|hanno dovuto) (?:disdire|rinunciare|annullare)$AND_NO_MORE))""" +
            """(?![\p{L}])""",
    )

/** The sender's own call-off, or a word of the reader's, keeps the sentence about the visit. */
private val OF_THE_READER_TOO =
    foldedRegex(
        """(?<![\p{L}])(?:i|we|i'm|i've|we've|we're|ich|wir|je|nous|you|your|ihnen|dich|dir|euch|""" +
            """ihr(?:e[mnrs]?)? (?:termin|besuch)|vous|votre|vos|toi|""" +
            """ta|ton|ti|vi|la sua|il suo)(?![\p{L}])""",
    )

private const val COUNT =
    """(?:\d{1,2}|two|three|four|five|six|seven|eight|nine|ten|eleven|twelve|zwei|drei|vier|fünf|sechs|sieben|""" +
        """acht|neun|zehn|zu (?:zweit|dritt|viert|fünft|sechst|siebt|acht|neunt|zehnt)|deux|trois|quatre|cinq|six|""" +
        """sept|huit|neuf|dix|due|tre|quattro|cinque|sei|sette|otto|nove|dieci)"""

/** "…, so we're eight now" counts who is still coming. It does not make the sentence the sender's own. */
private val HEADCOUNT =
    foldedRegex(
        """,? (?:so |also |donc |du coup |quindi |perciò )?(?:(?:we|there)(?:'re|'ll be| are| will be)|""" +
            """wir sind(?: also)?|(?:also )?sind wir|nous (?:serons|sommes)|on (?:est|sera|ne sera)|siamo|saremo)""" +
            """(?: (?:now|only|just|nur|noch|jetzt|plus que|in|zu)){0,3} $COUNT(?![\p{L}])[^.!?]*""",
    )
