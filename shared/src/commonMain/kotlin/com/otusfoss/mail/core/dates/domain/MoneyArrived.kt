package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/*
 * What a later mail of a conversation says about the bill before it, read by its parts: money and a
 * word for its arrival, or a bill and a word for a mistake. In a mail of its own, "your payment
 * arrived" may be of any bill, so only a later mail asks here.
 */

/** Whether the folded [sentence] says that the reader's money came in. [title] is the mail's folded subject. */
internal fun saysTheMoneyIsIn(
    sentence: String,
    title: String,
): Boolean = saysTheReadersMoneyIsIn(sentence, title) || saysAllIsSettled(sentence)

/** "Your insurer has settled the bill", "all good on our side", "für Sie bleibt nichts zu tun". */
private fun saysAllIsSettled(sentence: String): Boolean =
    (sentence.statesAny(PAID_BY_ANOTHER) || NOTHING_TO_DO.containsMatchIn(sentence)) &&
        !ONLY_A_PART.containsMatchIn(sentence) &&
        !sentence.isSupposed()

private fun saysTheReadersMoneyIsIn(
    sentence: String,
    title: String,
): Boolean =
    sentence.replace(ABLE_TO, " ").let { said ->
        said.statesAny(MONEY_CAME) || said.statesAny(THANKS_FOR_MONEY) || said.statesAny(THAT_CAME)
    } &&
        !NOT_IN.containsMatchIn(sentence) &&
        !TO_THE_READER.containsMatchIn(sentence) &&
        !OTHER_OR_BACK.containsMatchIn(sentence) &&
        !EARLIER_BILL.containsMatchIn(sentence) &&
        FOR_A_MONTH.findAll(sentence).all { it.groupValues[1] in title }

/** Whether the folded [sentence] says that the bill was a mistake or that nothing is left of it. */
internal fun saysTheBillIsGone(sentence: String): Boolean =
    (
        sentence.statesAny(A_MISTAKE) ||
            sentence.statesAny(NOTHING_OPEN) ||
            (TO_BE_IGNORED.containsMatchIn(sentence) && !sentence.isSupposed())
    ) &&
        !THEN.containsMatchIn(sentence)

private const val PAYMENT_NOUN =
    """(?:payment|transfer|money|funds|cheque|\p{L}{0,12}zahlung|überweisung|geld|betrag|paiement|virement|""" +
        """règlement|chèque|pagamento|bonifico|versamento)(?![\p{L}])""" +
        """(?! (?:details|information|method|request|reminder|plan|link|date|terms|slip))"""

private const val CAME =
    """(?:received|arrived|see|c[ao]me (?:in|through)|gone through|went through|cleared|landed|reached us|""" +
        """zuordnen|zugeordnet|verbuchen|attribuer|abbinare|""" +
        """eingegangen|eingetroffen|angekommen|erhalten|verbucht|gutgeschrieben|reçue?|parvenue?|arrivée?|""" +
        """encaissée?|enregistrée?|ricevut[oa]|arrivat[oa]|pervenut[oa]|accreditat[oa]|incassat[oa])(?![\p{L}])"""

private const val BETWEEN = """(?: [^ .!?]{1,20}){0,6}? """

private val MONEY_CAME = foldedRegex("""(?<![\p{L}-])(?:$PAYMENT_NOUN$BETWEEN$CAME|$CAME$BETWEEN$PAYMENT_NOUN)""")

/** "We can see your payment", "wir konnten Ihre Zahlung zuordnen": it is there. */
private val ABLE_TO =
    foldedRegex("""(?<![\p{L}])(?:can(?= (?:now )?see)|konnten?|(?:avons|ai) pu|(?:abbiamo|ho) potuto)(?![\p{L}])""")

private val THAT_CAME =
    foldedRegex("""(?<![\p{L}])(?:that|it)(?:'s| has)(?: now| just)? (?:come|gone) through(?![\p{L}])""")

private val THANKS_FOR_MONEY =
    foldedRegex(
        """(?<![\p{L}])(?:thanks|thank you|danke?|merci|grazie)(?: [^ .!?]{1,14}){0,3}? (?:for|für|pour|per)""" +
            """(?: \p{L}{1,14}){0,3}? $PAYMENT_NOUN""",
    )

private val PAID_BY_ANOTHER =
    foldedRegex(
        """(?<![\p{L}])(?:insurer|insurance|\p{L}{0,14}versicherung|krankenkasse|kasse|mutuelle|assurance|""" +
            """assicurazione)$BETWEEN(?:settled|paid|covered|beglichen|bezahlt|übernommen|réglé|payé|""" +
            """pris en charge|pagato|saldato|coperto)(?![\p{L}])""",
    )

private val ONLY_A_PART =
    foldedRegex("""%|(?<![\p{L}])(?:parts?|teil\p{L}{0,8}|partie\p{L}{0,8}|parte|parzial\p{L}{1,6})(?![\p{L}])""")

private val NOTHING_TO_DO =
    foldedRegex(
        """(?<![\p{L}])(?:nothing (?:more |else |further )?(?:for you |you (?:need|have) )?to do|no further action|""" +
            """(?:don't|do not) (?:need|have) to do anything|all (?:good|sorted|settled) (?:on|at) our|""" +
            """nichts (?:mehr |weiter )?(?:zu tun|zu unternehmen|tun|unternehmen)|(?:damit|""" +
            """somit) ist alles erledigt|""" +
            """account is (?:now )?(?:clear|settled|up to date|paid up)|konto ist (?:nun |jetzt )?(?:ausgeglichen|""" +
            """beglichen)|""" +
            """compte est (?:à jour|soldé|réglé)|conto è (?:ora )?(?:in regola|saldato|a posto)|""" +
            """alles (?:erledigt|beglichen)|rien (?:d'autre )?à faire|aucune démarche|tout est (?:réglé|en ordre)|""" +
            """non deve fare (?:nulla|niente|altro)|tutto (?:a posto|saldato|in regola|sistemato))(?![\p{L}])""",
    )

/** "Not yet received", or an arrival still to come. */
private val NOT_IN =
    foldedRegex(
        """(?<![\p{L}])(?:not|never|nicht|nie|kein\p{L}{0,2}|pas|aucune?|non|nessun\p{L}?|yet|by|until|before|bis|""" +
            """avant|entro|will|wird|sera|sarà|dès|appena|details|daten)(?![\p{L}])|n't(?![\p{L}])""",
    )

/** Money that goes the other way: "you will receive the money", "Sie haben den Betrag erhalten". */
private val TO_THE_READER =
    foldedRegex(
        """(?<![\p{L}])(?:you(?:'ve|'ll| have| will| should)? (?:received?|get|got)|""" +
            """(?:haben|erhalten|bekommen) sie|""" +
            """sie (?:haben|erhalten|bekommen)|vous (?:avez|recevez|recevrez)|(?:ha|riceve|riceverà) )""",
    )

internal const val MONTH =
    """(january|february|march|april|may|june|july|august|september|october|november|december|januar|februar|märz|""" +
        """mai|juni|juli|oktober|dezember|janvier|février|mars|avril|juin|juillet|août|septembre|octobre|novembre|""" +
        """décembre|gennaio|febbraio|marzo|aprile|maggio|giugno|luglio|agosto|settembre|ottobre|dicembre)"""

/** "Your payment for the December invoice" is another bill's, unless the subject has that month too. */
private val FOR_A_MONTH =
    foldedRegex(
        """(?<![\p{L}])(?:for|für|pour|per|de|di|of)""" +
            """(?: (?:the|die|den|der|le|la|il|month of|monat|mois de|mese di))? """ +
            """$MONTH(?:rechnung)?(?![\p{L}])""",
    )

private val A_MISTAKE =
    foldedRegex(
        """(?<![\p{L}])(?:$BILL_NOUN(?![\p{L}])$BETWEEN(?:by mistake|by accident|in error|a mistake|an error|""" +
            """(?:ein )?(?:versehen|irrtum)|versehentlich|irrtümlich|fälschlicherweise|par erreur|une erreur|""" +
            """per errore|un errore|per sbaglio))(?![\p{L}])""",
    )

private val TO_BE_IGNORED =
    foldedRegex(
        """(?<![\p{L}])(?:(?:ignore|disregard)(?: \p{L}{1,10}){1,3} $BILL_NOUN|""" +
            """$BILL_NOUN$BETWEEN(?:gegenstandslos|ignorieren|zu ignorieren)|""" +
            """(?:bin|delete|discard|shred|throw away|jeter|jetez|cestin(?:i|are)|butt(?:i|""" +
            """are) via) $SMALL$BILL_NOUN|""" +
            """(?:werfen|wirf|schmeissen) [^.!?]{0,20}?$BILL_NOUN[^.!?]{0,12}? weg|""" +
            """(?:ne pas|ne plus) tenir compte de $SMALL$BILL_NOUN|(?:ignorer|ignorez) $SMALL$BILL_NOUN|""" +
            """(?:ignori|ignorare) $SMALL$BILL_NOUN|non ten(?:er|ga) conto della $SMALL$BILL_NOUN)(?![\p{L}])""",
    )

private const val SMALL = """(?:\p{L}{1,12} ){0,2}?"""

/** "Have you already paid? Then please ignore this invoice." */
private val THEN = wholeWords(listOf("then", "dann", "alors", "in tal caso", "in that case", "in diesem fall"))

private val NOTHING_OPEN =
    foldedRegex(
        """(?<![\p{L}])(?:nothing (?:is |else |more )?""" +
            """(?:left|more|further|outstanding|owing)(?: to pay| to settle)?""" +
            """(?=[ .,!]|$)(?! (?:until|before|yet|now|today))|""" +
            """waived (?:this|it|(?:the|your) (?:bill|invoice|full|whole)|the total)|""" +
            """(?:do not|don't|no longer) owe (?:us )?(?:anything|any money)|""" +
            """(?:nichts|kein betrag) (?:mehr )?(?:offen|zu (?:be)?zahlen|zu begleichen)|""" +
            """(?:nichts|keinen betrag)(?: \p{L}{1,10})? (?:mehr )?(?:schulden|schuldig)|""" +
            """(?:plus )?rien (?:d'autre )?à (?:payer|régler|verser)|""" +
            """(?:nulla|niente) (?:altro )?da (?:pagare|saldare|versare)|""" +
            """non deve (?:più )?(?:pagare|versare) (?:nulla|niente|più nulla))(?![\p{L}])""",
    )
