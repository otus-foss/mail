package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * A sentence can call something off and leave the reader's visit as it is: it speaks of an older
 * visit, of somebody else's, of an extra, of the sender's train or office, or of a move to another
 * room, or it goes on to say that the visit stays.
 */

/** Whether this folded sentence calls off something other than the visit the mail is about. */
internal fun isAboutAnother(sentence: String): Boolean =
    AN_EXTRA.containsMatchIn(whatIsOff(sentence)) ||
        AN_OLDER_ONE.containsMatchIn(sentence) ||
        SOMEBODY_ELSES.containsMatchIn(sentence) ||
        THE_SENDERS_WAY.containsMatchIn(sentence) ||
        TO_ANOTHER_ROOM.containsMatchIn(sentence) ||
        NEXT_DOOR.containsMatchIn(sentence) ||
        (ON_TOP.containsMatchIn(sentence) && !AS_ASKED.containsMatchIn(sentence)) ||
        STILL_ON.containsMatchIn(sentence)

/** An option, an extra or the shuttle that is off is no visit. "Your bus" may be the booked trip. */
private val AN_EXTRA =
    foldedRegex(
        """(?<![\p{L}])(?:l'option|l'opzione|the option|(?:die|das) (?:zusatz)?(?:option|extra)|the add-on|""" +
            """the optional [\p{L}-]{1,20}|le supplément|il supplemento|""" +
            """(?:the|le|la|der|il) (?:shuttle(?: bus)?|bus|navette|navetta|pendelbus|shuttlebus)|""" +
            """(?:the|die) (?:booking|admin|buchungs|service)[ -]?(?:fee|charge|gebühr)|""" +
            """(?:support|opening) (?:act|band|slot)|die vor(?:band|gruppe)|das vorprogramm|""" +
            """la première partie(?! de (?:la|l'|notre|votre))|""" +
            """l'apertura con|il gruppo (?:di apertura|spalla|ospite))(?![\p{L}])""",
    )

/** "We are sorry your last appointment had to be cancelled", "last Tuesday's class". */
private val AN_OLDER_ONE =
    foldedRegex(
        """(?<![\p{L}])(?:(?:last|previous|letzte[rnms]?|vorherige[rnms]?|derni(?:er|ere)|scors[oa]|""" +
            """ultim[oa]) (?:appointment|""" +
            """booking|class|lesson|session|termin|kurs|buchung|rendez-vous|cours|reservation|seance|""" +
            """appuntamento|prenotazione|lezione)""" +
            // "Your last class on 12 March" is the class of that day.
            """(?! (?:(?:on|of|am|vom|le|du|il|del) )?(?:(?:\p{L}{2,9}(?:day|tag|di)|mittwoch|dimanche|sabato|""" +
            """domenica),? )?(?:(?:the|den) )?(?:\d|$MONTH(?![\p{L}])))|""" +
            """(?:rendez-vous précédent|appuntamento precedente)|""" +
            """(?:yesterday|last (?:week|month|night|\p{L}{3,6}day))'s|gestrige[nrsm]?)(?![\p{L}])""",
    )

private const val SOMEBODY = """(?:herrn?|frau|mr\.?|mrs\.?|ms\.?|m\.|mme|monsieur|madame|signora?|sig\.(?:ra)?)"""

/** "Den Termin von Herrn Meier", "I had to cancel my own appointment". */
private val SOMEBODY_ELSES =
    foldedRegex(
        """(?<![\p{L}])(?:(?:cancel|call off|move|postpone|reschedule) (?:my|his|her|their)|""" +
            """(?:cancell?ed|called off|postponed|rescheduled) (?:his|her|their)|""" +
            """my (?:own )?appointment|(?:mein|sein)e?n? \p{L}{0,20}(?:termin|kurs)|mon rendez-vous|""" +
            """(?:annuler|reporter|déplacer) (?:mon|ma|son|sa|leur)|""" +
            """(?:il (?:mio|loro)|la (?:mia|loro)) (?:appuntamento|visita|lezione|prenotazione)|""" +
            """(?:von|of|de|di|del|della) $SOMEBODY)(?![\p{L}])""",
    )

/** "My train is cancelled, so I may be late", and not "I have to cancel, my train is late". */
private val THE_SENDERS_WAY =
    foldedRegex(
        """(?<![\p{L}])(?:my (?:train|flight|bus|tram|ferry|lift)|mein (?:zug|flug|bus)|meine (?:bahn|tram|fähre)|""" +
            """mon (?:train|vol|bus)|il mio (?:treno|volo|autobus)) (?:\p{L}{1,10} )?(?:cancell?ed|(?:been|""" +
            """got) cancell?ed|""" +
            """fällt|ausgefallen|gestrichen|annulé|supprimé|(?:stato )?(?:cancellato|soppresso))(?![\p{L}])""",
    )

private val TO_ANOTHER_ROOM =
    foldedRegex(
        """(?<![\p{L}])(?:(?:to|into) (?:studio|hall|court) (?:\d{1,3}|[a-z])|""" +
            """(?:to|into) (?:a|an|the|another|our|room) (?:[\p{L}\d]{1,14} )?""" +
            """(?:room|studio|hall|court|floor|building|branch|table|seat|\d{1,4})|""" +
            """(?:in|auf) (?:einen?|den|die|das|ein) (?:[\p{L}\d]{1,14} )?(?:raum|saal|halle|studio|stock|gebäude|""" +
            """tisch)|""" +
            """(?:dans|en|vers) (?:une?|la|le|l') ?(?:[\p{L}\d]{1,14} )?(?:salle|studio|étage|bâtiment)|""" +
            """(?:in |nella |nell'|al )(?:un'?a? ?|la )?(?:[\p{L}\d]{1,14} )?(?:sala|aula|studio|piano|""" +
            """edificio))(?![\p{L}])""",
    )

/** "We had to cancel the 9am class, but your appointment is not affected." */
private val STILL_ON =
    foldedRegex(
        """(?<![\p{L}])(?:$NAMED_DAY's (?:\p{L}{1,14} )?is (?:still )?on|""" +
            """(?:your|ihr\p{L}{0,2}|dein\p{L}{0,2}|der|votre|le|il|la|l') ?[^,;.!?]{0,40}?""" +
            """(?:is not affected|isn't affected|goes ahead|is still on|(?:is|remains) (?:unaffected|unchanged)|""" +
            """(?:ist|bleibt) (?:davon )?(?:nicht betroffen|bestehen|unverändert)|bleibt[.!]?$|""" +
            """n'est pas (?:concernée?|affectée?)|(?:est|reste) (?:maintenue?|inchangée?)|""" +
            """(?:resta|rimane) (?:confermat[oa]|invariat[oa]))|""" +
            """(?:does not|doesn't|will not|won't) (?:change|affect) your|(?:ändert|ne change|""" +
            """non cambia) (?:nichts|rien|nulla|niente))(?![\p{L}])""",
    )

/** "The late fee for your appointment has been cancelled": the fee is off, and the visit stays. */
internal val FEE_OFF =
    foldedRegex(
        """(?<![\p{L}])(?:(?:the|a|an|your|this) (?:[\p{L}-]{1,20} ){0,2}?(?:fee|charge|penalty|surcharge)s?""" +
            """(?: (?:for|on) (?:[^,.;:!?]|(?<=\d)\.){1,50}?)? (?:has been|have been|was|were|is|are)""" +
            """(?: now| also)? cancell?ed|""" +
            """(?:die|eine|ihre|deine|diese) (?:\p{L}{1,20} )?\p{L}{0,16}gebühr(?:en)?""" +
            """(?: für (?:[^,.;:!?]|(?<=\d)\.){1,50}?)? (?:wurde|wurden|ist|sind) """ +
            """(?:storniert|gestrichen|annulliert)|""" +
            """(?:la pénalité|les frais|vos frais)(?: (?:de|pour) [^,.;:!?]{1,50}?)? (?:a|ont) été annulée?s?|""" +
            """(?:la penale|il supplemento)(?: per [^,.;:!?]{1,50}?)? è stat[oa] annullat[oa])(?![\p{L}])""",
    )

/** A practice or an office that moved, or a new seat or gate, which is no moved appointment. */
internal val PLACE_MOVED =
    Regex(
        """(?<![\p{L}])(?:(?:practice|office|clinic|surgery|praxis|buro|cabinet|studio|ufficio)""" +
            """(?: (?:has|have|is|wurde|ist|a|s'est|si))?(?: (?:been|ete|e))? """ +
            """(?:moved|moving|umgezogen|verlegt|demenage|transfere|trasferit[oa])|""" +
            """we(?: have|'ve)? moved(?! your| the)|wir sind umgezogen|""" +
            """(?:seat|sitzplatz|siege|posto|(?:departure |boarding )?gate|abfluggate|porte d'embarquement)""" +
            """(?: number| assignment)?(?: (?:has|have|is|was|wurde|ist|a|e))?(?: (?:been|ete|stato))?""" +
            """(?: (?:auf|von) [\p{L}\d]{1,6}){0,2} (?:moved|changed|verlegt|geandert|deplace|change|spostato|""" +
            """cambiato))(?![\p{L}])""",
    )

/**
 * "Der Termin im Nachbarhaus", "the visit next door": a neighbour's, not the reader's. A fire next door
 * is only why the reader's visit is off.
 */
private val NEXT_DOOR =
    foldedRegex(
        """(?<![\p{L}])$CALLED_OFF_THING (?:im (?:nachbarhaus|nebenhaus)|(?:in the \p{L}{4,10} )?next door|""" +
            """(?:dans|de) l'immeuble voisin|(?:dans le|du) bâtiment voisin|(?:dans|de) la maison voisine|""" +
            """(?:nella casa|nel palazzo|nell'edificio|della casa|del palazzo) accanto)(?![\p{L}])""",
    )

/** "Your request for a cot": what was asked for on top of the booking. A request to change it is none. */
private val ON_TOP =
    foldedRegex(
        """(?<![\p{L}])(?:(?:request|anfrage|wunsch) (?:for|nach|um|auf) (?:a|an|ein(?:e[mn]?)?) |""" +
            """demande (?:de |d')(?:un(?:e)? )?|richiesta (?:di |d')(?:un[oa']? ?)?)""" +
            """(?!\p{L}{0,12}(?:cancel|storn|annul|disd|refund|erstatt|rembours|rimbors|chang|modif|report|""" +
            """rendez|termin|appuntamento|appointment|booking|reservation|réservation|prenotazione)|""" +
            """(?:new|another|different|later|earlier|neu|ander|nouvelle|autre|nuov|altr)\p{L}{0,3} )""",
    )

/** "Suite à votre demande de ce matin", "su richiesta di": the reason, not what is off. */
private val AS_ASKED =
    foldedRegex(
        """(?<![\p{L}])(?:following|after|as per|at|on|due to|suite à|après|conformément à|selon|à|come da|su|""" +
            """in seguito a(?:lla)?|dopo|auf|nach|gemäss|aufgrund) (?:\p{L}{1,10} )?""" +
            """(?:request|anfrage|wunsch|demande|richiesta)(?![\p{L}])""",
    )
