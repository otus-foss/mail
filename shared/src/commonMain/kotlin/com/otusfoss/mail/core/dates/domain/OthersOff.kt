package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * Somebody else's cancellation leaves the reader's visit: another guest, a colleague or a family who
 * cannot come, a support act or another extra of the evening.
 */

/** Whether the folded [sentence] says only that an extra is off, or that somebody else cannot come. */
internal fun isOffForAnother(sentence: String): Boolean =
    AN_EXTRA_OF_THE_EVENING.containsMatchIn(sentence) ||
        (ANOTHER_CANNOT.containsMatchIn(sentence) && !OF_THE_READER_TOO.containsMatchIn(sentence))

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
