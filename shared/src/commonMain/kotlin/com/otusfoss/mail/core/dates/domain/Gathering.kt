package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A get-together said between people, with no word for a visit: "We're still on for Sunday",
 * "on t'attend dimanche", "Es bleibt dabei, wir feiern am". The sentence has to say that it is
 * agreed, that the reader is expected, or that the sender hosts it. A question, a condition or a
 * "maybe" is turned away by the rules that hold for every visit.
 */

/** Where in [around] the sentence says that its day is agreed or that the reader is part of it. */
internal fun gathering(around: AroundDate): IntRange? = gatheringIn(around.all)

/** Where [said], a folded sentence, says that something is agreed or that the reader is part of it. */
internal fun gatheringIn(said: String): IntRange? =
    said
        .takeUnless { OPEN_TO_ALL.containsMatchIn(it) || ASKED_TO_DO.containsMatchIn(it) }
        ?.let {
            STILL_ON.find(it)
                ?: EXPECTED.find(it)
                ?: HOSTED.find(it)
                ?: AGREED_AGAIN.find(it)?.takeIf { _ -> TOGETHER.containsMatchIn(said) }
        }?.range

/** "We're still on for": what was agreed stands. */
private val STILL_ON =
    foldedRegex(
        """(?<![\p{L}])(?:(?<![\p{L}] )still (?:on|good) for|we(?:'re| are) still (?:on|good) for|""" +
            """es bleibt dabei|abgemacht)(?![\p{L}])""",
    )

/** The reader is waited for or invited by the one who writes. */
private val EXPECTED =
    foldedRegex(
        """(?<![\p{L}])(?:on (?:t'|vous )(?:attend|attendra|invite)|(?:je|nous) (?:t'|vous )(?:attends|""" +
            """attendrai|invite|invitons)|ich rechne (?:fest )?mit (?:dir|euch)|(?:ich|wir) (?:lade|laden) """ +
            """(?:dich|euch)|you(?:'re| are)(?: all)? expected|we(?:'re| are|'ll be) expecting you|""" +
            """(?:ti|vi) (?:aspetto|aspettiamo|invito|invitiamo))(?![\p{L}])""",
    )

/** "On vous invite à répondre", "you're expected to submit": a request, and no get-together. */
private val ASKED_TO_DO =
    foldedRegex(
        """(?<![\p{L}])(?:expected to|(?:invite|invitons|invito|invitiamo) (?:à|a) (?:vous |vi )?""" +
            """(?:répondre|confirmer|remplir|compléter|consulter|régler|payer|verser|envoyer|inscrire|""" +
            """télécharger|découvrir|participer|réserver|signer|rispondere|compilare|confermare|""" +
            """consultare|pagare|versare|inviare|iscrivere|iscrivervi|scaricare|scoprire|partecipare|""" +
            """prenotare|firmare))(?![\p{L}])""",
    )

/** The sender hosts it, or celebrates it with the reader. */
private val HOSTED =
    foldedRegex(
        """(?<![\p{L}])(?:wir feiern|we(?:'re| are) (?:celebrating|eating|having (?:dinner|lunch|brunch|drinks|""" +
            """a party))(?= at (?:ours|mine|our))|die (?:party|feier) steigt|(?:dinner|lunch|brunch|drinks|""" +
            """the party) is at (?:ours|mine|our place)|on (?:mange|fête ça|dîne) (?:chez (?:nous|moi))|""" +
            """(?:si mangia|cena|pranzo|festa) da (?:noi|me))(?![\p{L}])""",
    )

/** "Comme prévu", "confermato": agreed before, which needs somebody to be there with. */
private val AGREED_AGAIN =
    foldedRegex(
        """(?<![\p{L}])(?:es gilt|comme (?:prévu|convenu)|c'est (?:confirmé|entendu)|come (?:d'accordo|""" +
            """concordato|deciso)|(?:allora|quindi) confermato|as (?:we )?(?:agreed|planned)|""" +
            """it'?s (?:settled|sorted))(?![\p{L}])""",
    )

private val TOGETHER =
    foldedRegex(
        """(?<![\p{L}])(?:beim|bei (?:uns|mir|dir)|ours|mine|our place|chez (?:nous|moi)|da (?:noi|me)|party|""" +
            """dinner|lunch|brunch|essen|fondue|raclette|apéro|cena|pranzo|festa|fête|\p{L}{0,8}grill\p{L}{0,6})""" +
            """(?![\p{L}])""",
    )

/** A firm that celebrates its years, or a day that is open to whoever comes, is between no people. */
private val OPEN_TO_ALL =
    foldedRegex(
        """(?<![\p{L}])(?:\d{1,3} (?:years|jahre|ans|anni)|\p{L}{0,12}jubiläum|anniversary|""" +
            """(?:alle|unsere) kunden|all (?:our )?customers|(?:tous )?nos clients|i (?:nostri )?clienti|""" +
            """everyone(?:'s| is) welcome|jeder ist willkommen|inaugur\p{L}{0,8}|eröffnung|grand opening)""" +
            """(?![\p{L}])""",
    )
