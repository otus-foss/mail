package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether something in [sentence] speaks against a visit of the reader's on its date. Everything
 * that keeps a date from showing is here, so that a word this file does not know changes nothing.
 */
internal fun speaksAgainst(sentence: AroundDate): Boolean =
    with(sentence) {
        all.trimEnd().endsWith('?') ||
            isReplaced(this) ||
            !nothingIsOff(all.substringAfterReplaced()) ||
            isOnlyPossible(this) ||
            isAdvertised(all) ||
            isALimit(lead.substringAfterReplaced()) ||
            isPast(all) ||
            isFinished(all) ||
            isForSomethingElse("$head $rest") ||
            speaksOfParcels(all)
    }

/** What stands before "replaced by" is the old one, and only what follows it is said of the new one. */
private fun isReplaced(sentence: AroundDate): Boolean = REPLACED_BY.containsMatchIn(sentence.tail)

private fun String.substringAfterReplaced(): String = substring(endOfReplaced(this))

/** A condition or a "could" before the date, or a condition that runs on from its time. */
private fun isOnlyPossible(sentence: AroundDate): Boolean {
    // "I can do Thursday, I'll be with you" promises; the "can" only says so.
    val promised = if (WILL_BE.containsMatchIn(sentence.all)) CAN_DO.replace(sentence.head, " ") else sentence.head
    val head = POLITE.replace(promised, " ")
    return CONDITION_OR_MAY.containsMatchIn(head) ||
        CONDITION_OR_MAY.containsMatchIn(sentence.rest) ||
        PROPOSAL.containsMatchIn(POLITE.replace(sentence.all, " ")) ||
        ORDER_FIRST.containsMatchIn(sentence.all)
}

/** "Book in now and our fitter will come": the visit is what an order would bring. */
private val ORDER_FIRST =
    foldedRegex(
        """^ ?(?:(?:just|simply) )?(?:(?:book|order|reserve|sign up|call|reply|register)|""" +
            """(?:buchen|bestellen|reservieren|melden) sie|réservez|commandez|appelez|prenoti|chiami)""" +
            """(?![\p{L}])[^.!?,;]{0,40}?(?<![\p{L}])(?:and|und|et|e) """,
    )

private val CAN_DO = Regex("""(?<![\p{L}])i can (?:do|make|fit)(?![\p{L}])""")
private val WILL_BE = Regex("""(?<![\p{L}])i(?:'ll| will) be (?:with you|round)(?![\p{L}])""")

/** "We would like to confirm", "if you like": polite words that say nothing about the visit. */
private val POLITE =
    foldedRegex(
        """(?<![\p{L}])(?:(?:would|should) (?:like|love) (?:you )?to (?:confirm|remind|""" +
            """invite|welcome|see|join us|celebrate)|""" +
            """(?:as|wie) (?:you )?(?:requested|gewünscht|vereinbart|besprochen|convenu|concordato|richiesto)|""" +
            """s'il (?:vous|te) plait|se gentilmente|va bene,? come (?:mi |ci )?(?:ha|hai|avete) detto)(?![\p{L}])""",
    )

private val CONDITION_OR_MAY =
    Regex(
        wholeWords(
            listOf("if", "unless", "whether", "in case", "can", "could", "might", "shall", "should", "would") +
                listOf("falls", "wenn", "sofern", "sollten?", "ob", "kann", "können", "könnte", "könnten") +
                listOf("peut", "pouvons", "pouvez", "pourrait", "pourriez", "pourrions", "qualora") +
                listOf("puo", "puoi", "possiamo", "potete", "potrebbe", "potremmo") +
                listOf("maybe", "perhaps", "possibly", "vielleicht", "eventuell", "peut-être", "forse", "magari") +
                listOf("probably", "eventually", "wahrscheinlich", "probablement", "probabilmente") +
                listOf("if all", "wenn alles", "si tout", "se tutto"),
        ).pattern +
            """|(?<![\p{L}])$MAY_VERB(?![\p{L}])""" +
            """|(?<![\p{L}])(?:si (?:vous|tu|votre|ton|ta|on)|s'il|""" +
            """se (?:vuole|vuoi|volete|desidera|preferisce|il|lo|non))(?![\p{L}])""",
    )

/** A day asked for or offered, which nobody has taken yet. */
private val PROPOSAL =
    wholeWords(
        listOf("request(?:ed|s)?", "propos(?:e|ed|al)", "suggest(?:ed|ion)?", "preferred", "enquiry", "inquiry") +
            listOf("asked (?:for|about)", "option", "suit(?:s)? you", "wunschtermin", "anfrage", "terminvorschlag") +
            listOf("vorschlag(?:en)?", "schlagen", "passt", "demande de", "souhaitee?", "proposons", "convient") +
            listOf("richiesta", "proponiamo", "desiderat[oa]", "va bene"),
    )

/** Words that offer a day to whoever takes it, not one the reader has. */
private val INVITES_ANYONE =
    wholeWords(
        listOf("book (?:a|an|your|now|online|early|today|here)", "to book", "booking(?:s)? (?:is |are )?now") +
            listOf(
                "reserve (?:a|your|now)",
                "register",
                "registration (?:is )?(?:now )?open",
                "sign up",
                "join(?! us for (?:our|my) (?:wedding|party|birthday|christening|anniversary))",
            ) +
            listOf("availab(?:le|ility)", "(?:free|few|last|next|more) (?:slots?|spaces?|places?|appointments?)") +
            listOf("(?:slots?|spaces?|places?) (?:left|open)", "limited", "last chance", "don't miss") +
            listOf(
                "(?:from|ab|des|a partire da) (?:chf|eur|gbp|usd|£|€|\\$) ?\\d{1,6}",
                "introducing",
                "launch(?:es|ing)?",
                "(?:grand )?opening",
                "open (?:day|evening|house)",
            ) +
            listOf(
                "walk-?in",
                "every",
                "each",
                "weekly",
                "monthly",
                "discover",
                "enjoy",
                "win",
                "come (?:and(?! (?:$JOB_VERBS) )|along)",
            ) +
            listOf("(?:come|visit) (?:us|in)", "our (?:new|next open)") +
            listOf("buchen sie", "jetzt(?! am)", "melden sie sich", "melde dich", "reservieren sie", "verfügbar") +
            listOf("freie (?:termine|plätze)", "noch (?:plätze|termine)", "tag der offenen tür", "jede[nrs]?") +
            listOf("wöchentlich", "kommen sie vorbei", "reservez", "inscrivez", "disponibles?", "places restantes") +
            listOf(
                "portes ouvertes",
                // "Venez comme vous êtes" says how to come.
                "(?<!vous )venez(?! comme)",
                "chaque",
                "tous les",
                "prenota (?:ora|subito|il|la|un)",
                "iscriviti",
            ) +
            listOf("disponibil[ei]", "posti (?:liberi|limitati)", "porte aperte", "vieni", "ogni"),
    )

/** Words a booking may stand beside, which only advertise where nothing says it is booked. */
private val ADVERT_WORDS =
    wholeWords(
        listOf(
            "free(?! (?:parking|wi-?fi|cancellation))",
            "sales?",
            "ventes?",
            "saldi",
            "soldes",
            "sconti",
            "(?:next )?issue",
        ) +
            listOf(
                "awaits?",
                "waiting for you",
                "ausverkauf",
                "schlussverkauf",
                "rabatt\\p{L}{0,3}",
                "gratis",
                "kostenlos\\p{L}{0,2}",
                "gratuit\\p{L}{0,2}",
            ) +
            listOf("open(?:s)?", "closed?", "closes", "geoffnet", "offnet", "geschlossen", "ouvert\\p{L}{0,2}") +
            listOf("apert[oaie]", "chius[oaie]"),
    )

private val TAKEN =
    foldedRegex(
        """(?<![\p{L}])(?:confirm|booked|scheduled|reserved|gebucht|bestätig|reserviert|reservee?|prenotat|conferm)""",
    )

private fun isAdvertised(all: String): Boolean =
    INVITES_ANYONE.containsMatchIn(all) || (praisesWares(all) && !TAKEN.containsMatchIn(all))

private fun praisesWares(all: String): Boolean =
    ADVERT_WORDS.containsMatchIn(all) ||
        (NEWNESS.containsMatchIn(all) && !isOnTheWayToTheReader(all) && !THEIR_NEW_ONE.containsMatchIn(all))

/** "Your new time" is the reader's own booking moved, "the fitting of your new suit" a visit: neither sells. */
private val THEIR_NEW_ONE =
    foldedRegex(
        """(?<![\p{L}])(?:(?:your|ihr\p{L}{0,2}|dein\p{L}{0,2}|votre|ton|il (?:suo|tuo)|la (?:sua|tua)) """ +
            """(?:new|neue\p{L}?|nouveau|nouvel(?:le)?|nuov[oa]) """ +
            """(?:time|date|slot|zeitpunkt|horaire|créneau|orario|$THING_PATTERN)|""" +
            """(?:fitting|adjustment|anprobe|anpassung|essayage|ajustement|prova) """ +
            """(?:of |for |de |del(?:la|lo|l')? ?|dei |degli |delle )?""" +
            """(?:your|ihre[rs]?|deine[rs]?|votre|vos|ton|tes|su[oaie]i?|tu[oaie]i?))(?![\p{L}])""",
    )

private val NEWNESS = wholeWords(listOf("new", "neue[rsn]?", "nouveau", "nouvelle", "nuov[oa]"))

/** Whether the words right before the date make it a limit or a start: "by", "from", "seit". */
internal fun isALimit(lead: String): Boolean = LIMIT.containsMatchIn(lead)

private val LIMIT =
    foldedRegex(
        """(?<![\p{L}])(?:by|before|until|till|since|from|after|as of|starting|bis(?: zum| spatestens)?|""" +
            """vor(?: dem)?|seit(?: dem)?|ab(?: dem)?|nach dem|spatestens(?: am)?|avant(?: le)?|""" +
            """jusqu'(?:au|a)|depuis(?: le)?|des le|a partir du|apres(?: le)?|entro(?: il)?|prima d[\p{L}']{0,5}|""" +
            """fino a[l]?|dal|a partire dal|dopo(?: il)?)(?: (?:the|on|le|il))?[ ,:(]*$""",
    )

/** "Your appointment on … was": news of a visit that has been. "Was booked for" is not. */
private fun isPast(all: String): Boolean = PAST.containsMatchIn(all)

private val PAST =
    foldedRegex(
        """(?<![\p{L}])(?:(?:was|were|war|waren|etait|etaient|avait|era|erano|aveva|hatte|hatten)(?![\p{L}])""" +
            """(?! (?:\p{L}{1,14} )?(?:booked|confirmed|scheduled|arranged|reserved|made|gebucht|bestätigt|""" +
            """reserviert|vereinbart|confirmee?|reservee?|fixee?|prenotat|confermat|fissat))|""" +
            """(?:took place|fand statt|a eu lieu|si e tenut[oa]|attending|attended|missed|verpasst|""" +
            """manquee?|for (?:coming|your visit)|last (?:visit|appointment))(?![\p{L}]))""",
    )

/** "Your service appointment is complete": done. A booking that is complete has been made. */
private fun isFinished(all: String): Boolean = FINISHED.containsMatchIn(all) && !MADE.containsMatchIn(all)

private val FINISHED =
    wholeWords(
        listOf("is (?:now )?completed?", "has been completed", "ist (?:nun |jetzt )?abgeschlossen") +
            listOf("est (?:désormais |maintenant )?terminée?", "è (?:stato )?(?:concluso|completato|terminato)"),
    )

/** What is complete once it is made. */
private val MADE =
    wholeWords(
        listOf("booking", "reservation", "registration", "order", "\\p{L}{0,12}buchung", "reservierung") +
            listOf("anmeldung", "bestellung", "réservation", "inscription", "commande", "prenotazione") +
            listOf("iscrizione", "ordine"),
    )

/** Whether the words that lead to the date give it to something else than the visit. */
private fun isForSomethingElse(words: String): Boolean = OTHER_PURPOSE.containsMatchIn(words)

private val OTHER_PURPOSE =
    wholeWords(
        listOf("(?:call|ring|phone|text|email|e-mail|contact|writ(?:e|ing) to) (?:you|us|me)") +
            listOf("rufen (?:wir )?(?:sie|dich)") +
            listOf("anrufen", "rappellerons", "appellerons", "chiameremo", "contatteremo", "send(?:ing|s)?", "sent") +
            listOf(
                "senden",
                "schicken?",
                "schickt",
                "envoy\\p{L}{0,4}",
                "enverr\\p{L}{0,4}",
                "invi(?:o|amo|eremo|ato)",
            ) +
            listOf("publish\\p{L}{0,3}", "release[ds]?", "posted", "charged", "billed", "debited", "taken") +
            listOf("re-?opens?", "ouvrira\\p{L}{0,2}", "si (?:chiude|apre)", "freigeschaltet", "schliesst", "on sale") +
            listOf("broadcast", "bids?", "tender", "survey", "umfrage", "sondage", "sondaggio", "renew\\p{L}{0,3}") +
            listOf("rinnovo", "renouvellement", "verlangert") +
            listOf(
                "abgebucht",
                "betrag",
                "amount",
                "montant",
                "importo",
                "addebit\\p{L}{0,4}",
                "call-?back",
                "ruckruf",
            ) +
            listOf("richiamata", "draw", "raffle", "tirage", "ziehung", "verlosung", "estrazione") +
            listOf("abgebucht", "prelevee?", "addebitat[oa]", "invoice", "receipt", "\\p{L}{0,16}rechnung") +
            listOf("facture", "fattura", "payment", "zahlung", "paiement", "pagamento", "reply", "respond", "rsvp") +
            listOf("antwort\\p{L}{0,3}", "repond\\p{L}{0,3}", "rispond\\p{L}{0,4}", "deadline", "due", "expires?") +
            listOf("frist", "fallig", "echeance", "scadenza", "maintenance", "outage", "power", "water", "strom") +
            listOf("wasser", "results?", "ready", "bereit", "pret", "pronto", "account", "statement", "system"),
    )
