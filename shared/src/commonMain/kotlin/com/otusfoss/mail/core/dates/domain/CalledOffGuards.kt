package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether [sentence], folded, states that this visit or booking was called off. The finder, the
 * booking data and the conversation all ask here.
 */
internal fun saysCalledOff(sentence: String): Boolean =
    mayCallOff(sentence) &&
        saysSo(if (VISIT_WORDS.containsMatchIn(sentence)) sentence else PLACE_MOVED.replace(sentence, " "))

/**
 * "There is no class" reads like a denial, and is none. The sender's own jazz night is not the
 * reader's visit.
 */
private fun saysSo(words: String): Boolean =
    if (NO_CLASS.containsMatchIn(words)) {
        words.statesAny(NO_CLASS)
    } else {
        !VERB_FIRST_CONDITION.containsMatchIn(words) &&
            !DENIED.containsMatchIn(words) && !OWN_NEWS.containsMatchIn(words) && !isAboutAnother(words) &&
            happened(words)
    }

/** Whether [text], folded, holds any of the words this is about, which most sentences and mails do not. */
internal fun mayCallOff(text: String): Boolean = STEMS.any { it in text }

/** Whether [sentence] says that something does not take place, without a word for cancelled. */
internal fun saysDoesNotHappen(sentence: String): Boolean =
    NOT_HAPPENING.containsMatchIn(sentence) ||
        (VISIT_WORDS.containsMatchIn(sentence) && DROPS_OUT.containsMatchIn(sentence))

private fun happened(sentence: String): Boolean =
    sentence.statesAny(CALLED_OFF) ||
        OFF_ALONE.matches(sentence) ||
        saysSenderCallsOff(sentence) ||
        (SORRY.containsMatchIn(sentence) && sentence.statesAny(MUST)) ||
        // "Your e-mail address is not confirmed" is about no booking.
        (NEEDS_A_BOOKING.any { sentence.statesAny(it) } && namesABooking(sentence)) ||
        (pointsAtOne(sentence) && saysDoesNotHappen(sentence) && statesItDoesNotHappen(sentence))

private fun statesItDoesNotHappen(sentence: String): Boolean =
    sentence.statesAny(NOT_HAPPENING) || sentence.statesAny(DROPS_OUT)

/** "It will not go ahead" needs something to be: a thing that is booked, the reader's, or a day. */
private fun pointsAtOne(sentence: String): Boolean =
    namesABooking(sentence) ||
        THE_READERS.containsMatchIn(sentence) ||
        SORRY.containsMatchIn(sentence) ||
        writtenDates(sentence, sentence).isNotEmpty()

/** Whether the folded subject [title] says so. A policy or an insurance in it says nothing. */
internal fun callsOff(title: String): Boolean {
    val news = PLACE_MOVED.replace(ABOUT_CANCELLING.replace(title, " "), " ")
    return news.statesAny(OFF_WORDS) || (saysDoesNotHappen(news) && statesItDoesNotHappen(news))
}

/** "Fällt Ihr Zug aus, ist die Zugbindung aufgehoben" asks what if, with no "wenn". */
private val VERB_FIRST_CONDITION =
    foldedRegex(
        """^(?:fällt|fallen|sollten?)(?![\p{L}])[^.!?,]{0,60}, ?""" +
            """(?:ist|sind|so|dann|wird|werden|erhalten|bekommen|können|kann|gilt|haben|melden)(?![\p{L}])""",
    )

/** Parts of every word below, so a text without one of them is not read sentence by sentence. */
private val STEMS =
    listOf("cancel", "called off", "move", "moving", "schedul", "postpon", "absag", "abgesagt", "storn") +
        listOf(
            "verschob",
            "verschieb",
            "gestrichen",
            "annul",
            "disdett",
            "rinvi",
            "spost",
            "anticip",
            "posticip",
            "report",
            "deplac",
        ) +
        listOf("supprim", "soppress", "statt", " aus", "ahead", "place", "lieu", "luogo", "terr", "entfall") +
        listOf(
            "confirm",
            "bestatig",
            "bestaetig",
            "confermat",
            "honou",
            "honor",
            "host",
            "seat",
            "accommodate",
            "see you",
        ) +
        listOf("empfangen", "behandeln", "bedienen", "recevoir", "ricever", "visitar") +
        listOf("another", "new ", "nuova", "autre", "nouvelle", "anderen", "neuen", "salta", "someone else") +
        listOf("there ", "there's", "kein", "pas de", "non c", "operat", "diary", "calendar", "status") +
        listOf("statut", "stato", " off", "pushed", "put back", "losch", "loesch", "disdir", "rimand") +
        listOf("abzusag", "streich", "verleg", "ausfall", "wahrnehm", "einhalt", "durchfu", "anbieten", "decal") +
        listOf("maintenir", "assurer", "rispett", "manten", "garantir", "rearrang", "cannot", "can't", "able to") +
        listOf("can not", "can no", "svolger", "tenersi", "vederl", "vederti", "happen", "klappt") +
        listOf("kommen", "venir", "sospes", "schaff", "no class", "halten") +
        listOf("nobody", "no one", "passer", "pas la", "non posso", "non possiamo") +
        listOf("closed", "geschloss", "haben zu", "ferm", "chius", "released")

/** The dot in "27. Januar" ends no sentence. */
private const val UNTIL_REFUSED = """(?:[^.!?]|(?<=\d)\.){0,60}?"""

private const val DROPPED =
    """(?:[^.!?]|(?<=\d)\.){0,60}?(?<![\p{L}])""" +
        """(?:abgesagt|absagen|storniert|stornieren|verschoben|verschieben|gestrichen|gelöscht|annulliert)(?![\p{L}])"""

private val OFF_WORDS =
    wholeWords(
        listOf("cancell?ed", "cancellation", "moved", "rescheduled", "postponed", "abgesagt", "absage") +
            listOf("storniert", "stornierung", "verschoben", "annulée?", "annulation", "reportée?") +
            listOf("annulliert", "annullierung", "annullation") +
            listOf("annullat[oa]", "annullamento", "cancellazione", "rinviat[oa]", "spostat[oa]") +
            listOf("\\p{L}{0,12}verschiebung", "\\p{L}{0,12}absage", "\\p{L}{0,12}stornierung") +
            listOf("storn(?:ierungs|o)bestätigung", "called off", "gestrichen", "supprimée?", "soppress[oa]"),
    )

/** A subject that is about how cancelling works, not about a cancellation. */
private val ABOUT_CANCELLING =
    Regex(
        """(?<![\p{L}])(?:free cancellation|""" +
            """cancellation (?:policy|terms|conditions|fees?|insurance|cover|protection|rights?)|""" +
            """(?:conditions|politique|frais|assurance) (?:d'|de l')annulation|""" +
            """(?:condizioni|politica|assicurazione|spese)(?: di)? (?:cancellazione|annullamento))(?![\p{L}])""",
    )

private val OFF_ALONE =
    Regex(
        """(?:cancell?ed|rescheduled|postponed|abgesagt|storniert|verschoben|gestrichen|annulliert|annulee?|""" +
            """annullat[oa]|disdett[oa]|supprimee?|soppress[oa])[.!]?""",
    )

/** An adverb, as in "a bien été annulée" or "è stata regolarmente annullata". */
private const val WORD = """\p{L}{1,20}"""
private const val ITALIAN = """(?:è(?: $WORD)?|è(?: $WORD)? stat[oa](?: $WORD)?)"""

private const val DONE = "(?:cancell?ed|moved|rescheduled|postponed|called off|pushed back|put back)"

private const val OUT_OF_THE_DIARY =
    """(?:(?:it|this|your \p{L}{1,20}) )?(?:out of|from) (?:the|our) (?:diary|calendar|schedule)"""

/** "Status: Cancelled", "Statut de la réservation : annulée". */
private const val CALLED_STATE =
    """(?<![\p{L}] )(?:(?:booking|reservation|appointment|flight) )?(?:status|statut|stato)""" +
        """(?: de (?:la|votre) réservation| della prenotazione)? ?: ?""" +
        """(?:cancell?ed|annulée?|storniert|annulliert|annullat[oa]|cancellat[oa])"""

/** As news of the reader's own: "Your cancellation is confirmed." */
private val CANCELLATION_CONFIRMED =
    listOf("your cancellation (?:is|has been) (?:confirmed|received|processed)") +
        listOf(
            "(?:ihre|deine) (?:stornierung|absage) (?:ist|wurde)(?: $WORD){0,3}? (?:bestätigt|eingegangen|verbucht)",
        ) +
        listOf("votre annulation (?:est|a)(?: bien)?(?: été)? (?:confirmée|enregistrée|prise en compte)") +
        listOf("la (?:tua|sua) (?:disdetta|cancellazione) è(?: stata)? (?:confermata|registrata|ricevuta)")

/** "We have cancelled the late fee for your appointment" leaves the appointment. */
private const val NO_FEE = """(?! (?:[\p{L}-]{1,20} ){0,2}(?:fees?|charges?|penalty|surcharge)(?![\p{L}]))"""

private val CALLED_OFF =
    Regex(
        wholeWords(
            listOf("(?:was|were|is|are|got)(?: \\p{L}{1,14}){0,2}? $DONE") +
                listOf("(?:has|have)(?: \\p{L}{1,14})? been $DONE") +
                listOf("we(?: have|'ve)? (?:cancell?ed|moved|rescheduled|postponed) your$NO_FEE") +
                listOf("we(?: have|'ve)? cancell?ed (?:the|this)$NO_FEE") +
                listOf("(?:have|has|'ve|been|was) (?:now )?(?:taken|removed) $OUT_OF_THE_DIARY") +
                listOf(CALLED_STATE, MOVING_YOURS) +
                CANCELLATION_CONFIRMED +
                listOf(
                    "unable to honou?r (?:this|your|the)",
                    "(?:given|gave) (?:your|the) (?:slot|place) to someone else",
                ) +
                listOf(
                    "(?:can ?not|can't|won't be able to|are unable to) (?:host|seat|accommodate|see) you$NOT_ON_A_LIST",
                ) +
                listOf("non (?:potremo|potro) (?:visitarla|visitarti)") +
                listOf("(?:wir|ich) (?:sie|dich|euch)$UNTIL_REFUSED nicht (?:empfangen|behandeln|bedienen)") +
                listOf("we(?:'ll| will)? (?:need|have) to (?:find|arrange|agree) (?:a new|another) (?:date|day|time)") +
                listOf(
                    "müssen(?: wir)?(?: leider)? einen (?:neuen|anderen) (?:termin|tag) (?:finden|vereinbaren|suchen)",
                ) +
                listOf("nous devons (?:convenir d'|trouver |fixer )(?:une )?(?:autre|nouvelle) date") +
                listOf("dobbiamo (?:fissare|trovare|concordare) (?:un'altra|una nuova) data") +
                listOf("received your cancellation", "ihre absage erhalten", "bien reçu votre annulation") +
                listOf("ricevuto la tua disdetta", "ricevuto la sua disdetta") +
                listOf("a(?: $WORD)? été(?: $WORD)? (?:annulée?|reportée?|déplacée?|supprimée?)") +
                listOf("est(?: $WORD){0,2}? (?:annulée?|reportée?|supprimée?)") +
                listOf("(?:sont|ont(?: $WORD)? été(?: $WORD)?) (?:annulée?s|reportée?s|supprimée?s)") +
                listOf(
                    "$ITALIAN (?:annullat|sospes|rinviat|spostat|disdett|cancellat|soppress)[oa]",
                ) +
                listOf("(?:sono|sono(?: $WORD)? stat[ie](?: $WORD)?) (?:annullat[ie]|soppress[ie])"),
        ).pattern + """|(?<![\p{L}])(?:wurde|wurden|ist|sind|wird)(?![\p{L}])$DROPPED""",
    )

/** A word, or a day with its ordinal dot. */
private const val TOKEN = """(?:\d{1,2}\.|[^ .!?]{1,20})"""

/** What does not take place, in the four languages. A delay is none of these: the day stands. */
private val NOT_HAPPENING =
    foldedRegex(
        """(?<![\p{L}])(?:""" +
            """(?:can ?not|can't|can no longer|could not|couldn't|will not|won't|will no longer|is not|isn't|""" +
            """are not|aren't)(?: now| be| \p{L}{1,12}ly)? (?:go(?:ing)? ahead|take place|taking place|""" +
            """happen(?:ing)?|honou?red)|""" +
            """(?:flight|flug|train|coach|ferry|service|vol|volo)(?: $TOKEN){0,6}? """ +
            """(?:will not|won't|is not|isn't)(?: be)? (?:operat(?:e|ing)|running)|""" +
            """(?:kann|können|wird|werden)(?: $TOKEN){0,6}? nicht(?: mehr)? stattfinden|""" +
            """(?:findet|finden)(?: $TOKEN){0,6}? nicht(?: mehr)? statt|""" +
            // "Es fällt nichts aus" says the opposite.
            """(?:fällt|fallen)(?:(?! nichts? )(?: $TOKEN)){0,4}? aus|klappt(?: $TOKEN){0,3}? nicht|""" +
            """ne (?:pourra|pourront|peut|peuvent)(?: \p{L}{1,14}ment)? (?:pas|plus) """ +
            """(?:avoir lieu|être (?:honorée?|maintenue?))|""" +
            """n'au(?:ra|ront|rait)(?: \p{L}{1,14}ment)? (?:pas|plus) lieu|""" +
            """non (?:potra(?:nno)? (?:(?:avere|aver) (?:piu )?luogo|svolgersi|tenersi)|""" +
            """avra(?:nno)? (?:piu )?luogo|""" +
            """si terra(?:nno)?)|e saltat[oa])(?![\p{L}])""",
    )

private val YOU_CANCELLED =
    Regex(
        wholeWords(
            listOf("you(?: have|'ve)? cancell?ed (?:your|the|this)", "vous avez annulé", "tu as annulé") +
                listOf("(?:hai|ha|avete) (?:annullato|disdetto)"),
        ).pattern + """|(?<![\p{L}])(?:du hast|sie haben)(?![\p{L}])$DROPPED""",
    )

private val NEEDS_A_BOOKING by lazy { listOf(UNCONFIRMED, YOU_CANCELLED, IS_OFF, WE_CANCELLED) }

/** "Friday's session is off": the visit opens the sentence and nothing follows. A reminder can be off too. */
internal val IS_OFF =
    Regex(
        """^(?:[\p{L}'-]{1,20} ){0,2}(?:class|lesson|session|course|show|concert|performance|screening|tour|""" +
            """match|training|rehearsal|event|dinner|appointment) (?:is|are)(?: now)? off[.!]?$""",
    )

private const val DONE_DE = "(?:abgesagt|storniert|annulliert|gestrichen|gelöscht|verschoben)"

/** The booked thing itself as the object, since a fee or a rule can be cancelled too. */
private val WE_CANCELLED =
    Regex(
        wholeWords(
            listOf(
                "(?:wir haben|ich habe) (?:den|die|das|ihre[nm]?|deine[nm]?)(?: $WORD)? " +
                    "\\p{L}{0,20}(?:termin|buchung|reservierung|reservation|kurs|bestellung|fahrt|führung|stunde|" +
                    "besuch)(?: $WORD){0,3}? $DONE_DE",
            ) +
                listOf(
                    "(?:nous avons|j'ai)(?: $WORD)? (?:annulée?|reportée?|déplacée?) (?:votre|la|le|cette|ce|ton|ta) " +
                        "(?:$WORD )?(?:réservation|rendez-vous|séance|cours|commande|visite)",
                ) +
                listOf(
                    "(?:abbiamo|ho)(?: $WORD)? (?:annullato|disdetto|rinviato|spostato|cancellato) (?:la |il |lo )" +
                        "(?:(?:tu|su|vostr)[oa] )?(?:prenotazione|appuntamento|corso|lezione|visita|spettacolo|ordine)",
                ) +
                listOf(
                    "(?:we (?:hereby )?confirm|(?:wir bestätigen|bestätigen wir)(?: ihnen| dir)?|" +
                        "nous (?:vous )?confirmons|" +
                        "(?:(?:vi|le|ti) )?confermiamo) (?:(?:the|your|die|la) |l')?" +
                        "(?:cancellation|annullierung|stornierung|absage|annulation|annullamento|cancellazione|" +
                        "disdetta)(?! (?:policy|terms|fee))",
                ),
        ).pattern,
    )

/** A line that states that the booking the mail is about is cancelled, without naming it. */
internal fun saysItsStateIsOff(sentence: String): Boolean = STATE_LINE.matches(sentence)

private val STATE_LINE = Regex(wholeWords(CANCELLATION_CONFIRMED + CALLED_STATE).pattern + """[.!]?""")

/** "Your appointment has not been moved" says that everything stays. */
internal val DENIED =
    Regex(
        """(?:(?<![\p{L}])(?:not|never|nicht|nie|pas|jamais|non)|n't)(?: [\p{L}']{1,14}){0,2} """ +
            """(?:cancel|called off|moved|rescheduled|postponed|changed|abgesagt|stornier|verschob|verlegt|""" +
            """gestrichen|geloe?sch|annul|disdett|supprim|soppress|deplace|reporte|spostat|rinviat)""",
    )

/** "entfällt" also speaks of a fee, so it counts only beside a word for the visit. */
private val DROPS_OUT = foldedRegex("""(?<![\p{L}])(?:entfällt|entfallen)(?![\p{L}])""")

/** "muss abgesagt werden" is a rule of the house; with "leider" it is about this visit. */
private val MUST = foldedRegex("""(?<![\p{L}])(?:muss|musste|müssen|mussten)(?![\p{L}])$DROPPED""")

private val SORRY = wholeWords(listOf("leider", "unfortunately", "sadly", "sorry", "malheureusement", "purtroppo"))

private val THE_READERS =
    wholeWords(
        listOf("your", "ihr(?:e[mnrs]?)?", "dein(?:e[mnrs]?)?", "euer", "eure[mnrs]?", "votre", "vos", "ton", "ta") +
            listOf("tes", "il tuo", "il suo", "la tua", "la sua", "i tuoi", "i suoi"),
    )

private val UNCONFIRMED =
    foldedRegex(
        """(?:(?<![\p{L}])(?:not|cannot|nicht|pas|non)|n't)""" +
            """(?: (?:yet|be|been|pu|etre|ete|encore|e|ancora|stat[oa])){0,3}""" +
            """ (?:confirmed|bestätigt|confirmee?|confermat[oa])(?![\p{L}])""",
    )
