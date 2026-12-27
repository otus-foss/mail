package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A get-together said between people, with no word for a visit: "We're still on for Sunday",
 * "on t'attend dimanche", "Es bleibt dabei, wir feiern am". The sentence has to say that it is
 * agreed, that the reader is expected, or that the sender hosts it. A question, a condition or a
 * "maybe" is turned away by the rules that hold for every visit, and a shop's occasion by
 * [waitsForWhoeverComes].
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

/**
 * Whether [said] needs no hour: what was agreed before, and a meal or a celebration at the sender's
 * home, as in "es bleibt dabei, wir feiern am Sonntag bei uns".
 */
internal fun isAgreedAtHome(said: String): Boolean =
    (STILL_ON.containsMatchIn(said) || AGREED_AGAIN.containsMatchIn(said)) &&
        HOME.containsMatchIn(said) &&
        (HOSTED.containsMatchIn(said) || MEAL.containsMatchIn(said)) &&
        gatheringIn(said) != null

/**
 * The sentence without a remark on what not to bring: "Bring nichts mit", "non portate niente". It
 * says no to a cake or a bottle, and not to the day. Blanked at its own length, so places keep.
 */
internal fun withoutWhatNotToBring(said: String): String = BRING_NOTHING.replace(said) { " ".repeat(it.value.length) }

internal fun AroundDate.withoutWhatNotToBring(): AroundDate =
    AroundDate(
        all = withoutWhatNotToBring(all),
        head = withoutWhatNotToBring(head),
        lead = withoutWhatNotToBring(lead),
        tail = withoutWhatNotToBring(tail),
    )

private val BRING_NOTHING =
    foldedRegex(
        """(?<![\p{L}])(?:(?:bring|bringt|bringen sie)(?: bitte| ja)? (?:nichts|kein\p{L}{0,2})|""" +
            """(?:nichts|kein\p{L}{0,2}(?: \p{L}{1,14})?) (?:mitbringen|mitzubringen|mitnehmen)|""" +
            """non (?:portate|portare|porta|serve portare)(?: niente| nulla)?|(?:niente|nulla) da portare|""" +
            """(?:n'|ne )(?:apportez|apporte|amenez) (?:rien|pas)|rien (?:à|a) apporter|""" +
            """pas besoin d'apporter|(?:no need|not necessary) to (?:bring|pack)|nothing to bring|""" +
            """(?:needn't|don't need to|do not need to|don't|do not) bring(?: anything| a thing)?)(?![\p{L}])""",
    )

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
            """the party) (?:is )?at (?:ours|mine|our place)|on (?:mange|fête ça|dîne) (?:chez (?:nous|moi))|""" +
            """(?:si mangia|cena|pranzo|festa) da (?:noi|me))(?![\p{L}])""",
    )

/** "Comme prévu", "confermato": agreed before, which needs somebody to be there with. */
private val AGREED_AGAIN =
    foldedRegex(
        """(?<![\p{L}])(?:es gilt|comme (?:prévu|convenu)|c'est (?:confirmé|entendu)|come (?:d'accordo|""" +
            """concordato|deciso)|(?:allora|quindi) confermato|as (?:we )?(?:agreed|planned)|""" +
            """it'?s (?:settled|sorted))(?![\p{L}])""",
    )

private const val AT_HOME =
    "bei (?:uns|mir)|at (?:ours|mine|our place|my place)|chez (?:nous|moi)|da (?:noi|me)"

private const val MEALS =
    "party|dinner|lunch|brunch|essen|fondue|raclette|apéro|cena|pranzo|festa|fête|\\p{L}{0,8}grill\\p{L}{0,6}"

private val HOME = foldedRegex("""(?<![\p{L}])(?:$AT_HOME)(?![\p{L}])""")
private val MEAL = foldedRegex("""(?<![\p{L}])(?:$MEALS)(?![\p{L}])""")
private val TOGETHER = foldedRegex("""(?<![\p{L}])(?:beim|bei dir|ours|mine|our place|$AT_HOME|$MEALS)(?![\p{L}])""")

/** A firm that celebrates its years, or a day that is open to whoever comes, is between no people. */
private val OPEN_TO_ALL =
    foldedRegex(
        """(?<![\p{L}])(?:\d{1,3} (?:years|jahre|ans|anni)|\p{L}{0,12}jubiläum|anniversary|""" +
            """(?:alle|unsere) kunden|all (?:our )?customers|(?:tous )?nos clients|i (?:nostri )?clienti|""" +
            """everyone(?:'s| is) welcome|jeder ist willkommen|inaugur\p{L}{0,8}|eröffnung|grand opening)""" +
            """(?![\p{L}])""",
    )
