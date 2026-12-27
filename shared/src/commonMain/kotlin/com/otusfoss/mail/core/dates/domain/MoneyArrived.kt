package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/*
 * What a later mail of a conversation says about the bill before it, read by its parts: money and a
 * word for its arrival, or a bill and a word for a mistake. In a mail of its own, "your payment
 * arrived" may be of any bill, so only a later mail asks here.
 */

/**
 * Whether the folded [sentence] says that the reader's money came in, or that all is settled. [title]
 * is the mail's folded subject, and [namesMoney] says whether the mail speaks of money at all.
 */
internal fun saysTheMoneyIsIn(
    sentence: String,
    title: String,
    namesMoney: Boolean,
): Boolean = saysTheReadersMoneyIsIn(sentence, title) || saysAllIsSettled(sentence, namesMoney)

/** Whether the folded [page] names a sum, a bill or a way of paying. */
internal fun namesMoney(page: String): Boolean = MONEY_NAMED.containsMatchIn(page)

/**
 * "Your insurer has settled the bill", "all good on our side", "für Sie bleibt nichts zu tun". The
 * last also answers a table or a form given back, so it counts only in a mail that speaks of money.
 */
private fun saysAllIsSettled(
    sentence: String,
    namesMoney: Boolean,
): Boolean =
    (
        sentence.affirms(PAID_BY_ANOTHER) ||
            ACCOUNT_IS_CLEAR.containsMatchIn(sentence) ||
            (namesMoney && NOTHING_TO_DO.containsMatchIn(sentence)) ||
            saysTheReaderIsUpToDate(sentence, namesMoney)
    ) &&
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
        !MONEY_TO_THE_READER.containsMatchIn(sentence) &&
        !OTHER_OR_BACK.containsMatchIn(sentence) &&
        !A_REST_IS_OPEN.containsMatchIn(sentence) &&
        !saysThePaymentIsWrong(sentence) &&
        !EARLIER_BILL.containsMatchIn(sentence) &&
        isOfThisMonth(sentence, title)

/** "Nothing more to pay for April" is of April, unless the subject has that month too. */
private fun isOfThisMonth(
    sentence: String,
    title: String,
): Boolean = FOR_A_MONTH.findAll(sentence).all { it.groupValues[1] in title }

/** Whether the folded [sentence] says that the bill was a mistake or that nothing is left of it. */
internal fun saysTheBillIsGone(
    sentence: String,
    title: String,
): Boolean =
    (
        sentence.statesAny(A_MISTAKE) ||
            saysNothingIsOwed(sentence, title) ||
            sentence.saysToIgnore(TO_BE_IGNORED)
    ) &&
        !THEN.containsMatchIn(sentence)

/** Nothing for materials, for April or on top leaves the bill itself. */
private fun saysNothingIsOwed(
    sentence: String,
    title: String,
): Boolean =
    sentence.statesAny(NOTHING_OPEN) &&
        !FOR_ONE_THING.containsMatchIn(sentence) &&
        !A_REST_IS_OPEN.containsMatchIn(sentence) &&
        isOfThisMonth(sentence, title)

private const val PAYMENT_NOUN =
    """(?:payment|transfer|money|funds|cheque|\p{L}{0,12}zahlung|überweisung|geld|betrag|paiement|virement|""" +
        """règlement|chèque|pagamento|bonifico|versamento)(?![\p{L}])""" +
        """(?! (?:details|information|method|request|reminder|plan|link|date|terms|slip))"""

private const val CAME =
    """(?:received|arrived|see|c[ao]me (?:in|through)|gone through|went through|cleared|landed|reached us|""" +
        """zuordnen|zugeordnet|verbuchen|attribuer|abbinare|""" +
        """eingegangen|eingetroffen|angekommen|erhalten|verbucht|gutgeschrieben|reçue?s?|parvenue?s?|arrivée?s?|""" +
        """encaissée?s?|enregistrée?s?|ricevut[oaie]|arrivat[oaie]|pervenut[oaie]|accreditat[oaie]|""" +
        """incassat[oaie])(?![\p{L}])"""

/** A dot inside a number, as in "18.02.2027", ends no sentence. */
private const val BETWEEN = """(?: (?:[^ .!?]|(?<=\d)\.){1,20}){0,6}? """

private const val PAYMENT_OR_SUM =
    """(?:$PAYMENT_NOUN(?: (?:of|for|über|von|in höhe von|de|d'un montant de|di|per) $PAID_SUM)?|$THEIR_SUM)"""

/** "Ho visto il suo bonifico", and not "ho visto che il suo bonifico manca". */
private const val SEEN =
    """(?:seen|spotted|gesehen|vue?s?|visto)(?: (?!that|dass|que|che)\p{L}{1,12}){0,2}? """ +
        """(?:your|ihre|deine|eure|votre|ton|(?:il )?(?:suo|tuo|vostro)) $PAYMENT_NOUN|""" +
        """(?:ihre|deine|eure) $PAYMENT_NOUN (?:\p{L}{1,12} ){0,7}?gesehen(?![\p{L}])"""

private val MONEY_CAME =
    foldedRegex("""(?<![\p{L}-])(?:$PAYMENT_OR_SUM$BETWEEN$CAME|$CAME$BETWEEN$PAYMENT_OR_SUM|$SEEN)""")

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

private const val ITS_NUMBER = """(?: (?:n°|nr\.|no\.|n\.|nummer|number|numéro|numero)? ?\d[\d ./-]{2,20})?"""

private val ACCOUNT_IS_CLEAR =
    foldedRegex(
        """(?<![\p{L}])(?:account$ITS_NUMBER is (?:now )?(?:clear|settled|up to date|paid up)|""" +
            """\p{L}{0,14}konto$ITS_NUMBER ist (?:nun |jetzt |damit |somit )?(?:ausgeglichen|beglichen)|""" +
            """compte$ITS_NUMBER est (?:désormais |donc |maintenant )?(?:à jour|soldé|réglé)|""" +
            """conto$ITS_NUMBER è (?:ora |quindi )?(?:in regola|saldato|a posto)|alles beglichen)(?![\p{L}])""",
    )

private val MONEY_NAMED =
    foldedRegex(
        """£|€|\$|(?<![\p{L}])(?:chf|$BILL_NOUN|pay\p{L}{0,6}|fees?|amount|money|\p{L}{0,12}zahl\p{L}{0,8}|betrag|""" +
            """geld|\p{L}{0,12}gebühr(?:en)?|beitrag|paiement|payer|montant|""" +
            """frais|pagament[oi]|pagare|importo|quota|""" +
            """insurer|insurance|\p{L}{0,14}versicherung|assurance|assicurazione|deposit|account|konto|compte|""" +
            """conto)(?![\p{L}])""",
    )

private val NOTHING_TO_DO =
    foldedRegex(
        """(?<![\p{L}])(?:nothing (?:more |else |further )?(?:for you |you (?:need|have) )?to do|no further action|""" +
            """(?:don't|do not) (?:need|have) to do anything|all (?:good|sorted|settled) (?:on|at) our|""" +
            """nichts (?:mehr |weiter )?(?:zu tun|zu unternehmen|tun|unternehmen)|(?:damit|""" +
            """somit) ist alles erledigt|""" +
            """alles erledigt|""" +
            """(?:damit|somit) ist die (?:sache|angelegenheit) für (?:uns|mich) erledigt|""" +
            """(?:settles|closes) (?:it|the matter) (?:as far as we(?:'re| are) concerned|on our side)|""" +
            """l'affaire est (?:donc )?(?:réglée|close) pour nous|per noi la (?:questione|pratica) è chiusa|""" +
            """rien (?:d'autre )?à faire|aucune démarche|tout est (?:réglé|en ordre)|""" +
            """non deve fare (?:nulla|niente|altro)|tutto (?:a posto|saldato|in regola|sistemato))(?![\p{L}])""",
    )

/** "I've seen your payment, but it is 20 short." */
internal fun saysThePaymentIsWrong(sentence: String): Boolean = BUT_NOT_RIGHT.containsMatchIn(sentence)

private val BUT_NOT_RIGHT =
    foldedRegex(
        """(?<![\p{L}])(?:but|aber|jedoch|allerdings|mais|ma|però)(?![\p{L}])[^.!?]{0,60}?(?<![\p{L}])""" +
            """(?:short|wrong|too little|less|returned|bounced|falsch|zu wenig|fehl\p{L}{1,3}|zurück|""" +
            """manqu\p{L}{1,4}|faux|erroné|revenu|refusé|sbagliat[oa]|manca(?:no)?|tornat[oa]|rifiutat[oa])""" +
            """(?![\p{L}])""",
    )

/** "Not yet received", or an arrival still to come. */
private val NOT_IN =
    foldedRegex(
        """(?<![\p{L}])(?:not|never|nicht|nie|kein\p{L}{0,2}|pas|aucune?|non|nessun\p{L}?|yet|by|until|before|bis|""" +
            """avant|entro|will|wird|sera|sarà|dès|appena|details|daten|(?:noch|bisher|bislang) nichts|rien reçu)""" +
            """(?![\p{L}])|n't(?![\p{L}])""",
    )

/** Money that goes the other way: "you will receive the money", "Sie haben den Betrag erhalten". */
internal val MONEY_TO_THE_READER =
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
            """(?=[ .,!]|$)(?! (?:until|before|yet|now|today|to do|you need to do|for you to do))|""" +
            """waived (?:this|it|(?:the|your) (?:bill|invoice|full|whole)|the total)|""" +
            """(?:do not|don't|no longer) owe (?:us )?(?:anything|any money)|""" +
            """(?:nichts|kein betrag) (?:mehr )?(?:offen|zu (?:be)?zahlen|zu begleichen)|""" +
            """(?:nichts|keinen betrag)(?: \p{L}{1,10})? (?:mehr )?(?:schulden|schuldig)|""" +
            """(?:plus )?rien (?:d'autre )?à (?:payer|régler|verser)|""" +
            """(?:nulla|niente) (?:altro )?da (?:pagare|saldare|versare)|""" +
            """non deve (?:più )?(?:pagare|versare) (?:nulla|niente|più nulla)|""" +
            """nothing (?:left )?to pay(?! (?:until|before|yet|now|today))|no (?:balance|amount) (?:left|""" +
            """outstanding|owing|due)|(?:you're|you are|we're|we are) (?:now )?(?:all )?(?:paid up|square|quits)|""" +
            """(?:don't|do not|no longer) owe (?:us )?(?:a (?:single )?(?:penny|thing))|""" +
            """(?:schuldest|schuldet|schulden) (?:du |ihr |sie )?(?:uns|mir) (?:nun |jetzt )?(?:nichts|""" +
            """keinen cent)|""" +
            """(?:musst|müsst|müssen)(?: du| ihr| sie)? (?:uns )?nichts(?: mehr)? (?:überweisen|zahlen|bezahlen)|""" +
            """wir sind (?:damit )?quitt|nous sommes (?:donc )?quittes|""" +
            """ne (?:me |nous )?(?:devez|dois) (?:plus )?(?:rien|(?:plus )?un (?:seul )?centime)|""" +
            """n'avez (?:plus )?rien à (?:payer|régler|verser)|""" +
            """(?:plus|pas) un centime à|(?:siamo|sei) (?:pari|a posto con i pagamenti)|""" +
            """non (?:ci |mi )?(?:deve|dovete|devi) (?:più )?(?:nulla|niente)(?: (?:di )?più)?|""" +
            """non (?:deve|dovete|devi) (?:versare|pagare|saldare) (?:più )?(?:nulla|niente)|""" +
            """(?:credit note|gutschrift|avoir|nota di credito)(?: [^ .!?]{1,14}){0,4}? """ +
            """(?:full|whole|entire|ganzen|gesamten|total|intero|intera|tutta) (?:amount|sum|betrag|""" +
            """rechnungsbetrag|montant|importo|cifra|somme)|""" +
            """(?:credit note|gutschrift|avoir|nota di credito)(?: [^ .!?]{1,14}){0,4}? (?:montant total|""" +
            """l'intero importo))(?![\p{L}])""",
    )

/** "All square for the season" is of the whole bill. */
private const val A_TIME_SPAN =
    """season|year|term|month|quarter|moment|saison|jahr|monat|quartal|semester|année|mois|trimestre|stagione|""" +
        """anno|mese|semestre"""

/** "Nothing to pay for the materials" leaves the rest of the bill. */
internal val FOR_ONE_THING =
    foldedRegex(
        """(?<![\p{L}])(?:for|für|pour|per) (?:(?:the|die|den|das|le|la|les|il|lo|i|gli|this|diese[rsnm]?|cette|""" +
            """ce|questa|questo|your|ihre[nrs]?|votre|la sua|il suo) |l')?""" +
            """(?!(?:full|whole|entire|total|amount|invoice|bill|balance|rechnung|ganze|gesamte|betrag|facture|""" +
            """montant|totalité|fattura|bolletta|importo|intero|intera|tutta|the|die|den|das|le|la|les|il|lo|i|""" +
            """gli|l|you|us|this|that|it|now|today|diese[rsnm]?|cette|ce|questa|questo|""" +
            """your|ihre[nrs]?|votre|sie|dich|euch|uns|vous|toi|moi|voi|te|lei|$A_TIME_SPAN|$MONTH)(?![\p{L}]))""" +
            """\p{L}""",
    )

/** "Nothing to pay for delivery, the rest is as invoiced": one thing is free and the bill stands. */
internal fun saysOnlyOneThingIsFree(sentence: String): Boolean =
    (NOTHING_OPEN.containsMatchIn(sentence) && FOR_ONE_THING.containsMatchIn(sentence)) ||
        ONLY_AS_BILLED.containsMatchIn(sentence)

private val ONLY_AS_BILLED =
    foldedRegex(
        """(?<![\p{L}])(?:(?:only|just) (?:what|the amount)[^.!?]{0,30}?(?:invoice|bill)|""" +
            """(?:only|just) for [^.!?]{0,40}?on the (?:invoice|bill)|the rest (?:is )?as (?:invoiced|billed)|""" +
            """nur (?:das, )?was (?:auf|in) der rechnung|der rest (?:ist|bleibt) wie|""" +
            """(?:seulement|uniquement) (?:le montant|ce qui)[^.!?]{0,30}?facture|""" +
            """solo (?:quanto|quello)[^.!?]{0,30}?fattura)(?![\p{L}])""",
    )

private val A_REST_IS_OPEN =
    foldedRegex(
        """(?<![\p{L}])(?:in più|still (?:to come|owing|due|outstanding|open|owe)|steht noch aus|noch offen|""" +
            """manca(?:no)? ancora|reste (?:dû|à payer)|solde reste|pay the difference|zusätzlich|extra|""" +
            """en plus|on top|il (?:nous )?reste (?:encore )?\d|restano|rimangono)(?![\p{L}])""",
    )
