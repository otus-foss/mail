package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import kotlinx.datetime.LocalDate

/**
 * The kinds a mail can have no date of, whatever its dates say: it says the bill is paid, the plan
 * is cancelled or the appointment is off. A mailing list has no events, and deadlines only under a
 * [title], the folded subject, that speaks of one.
 */
internal fun ruledOut(
    title: String,
    lines: List<DateLine>,
    fromList: Boolean,
    dueAhead: Boolean,
): Set<DateKind> {
    val sentences = lines.distinctSentences()
    // The subject's line comes last, and it gives way to a body that asks for money.
    val body = Money(lines.dropLastWhile { it.folded in title })
    return buildSet {
        if (saysPaid(title, body, dueAhead) || saysBillOff(title, body, lines)) add(DateKind.Due)
        if (sentences.any(::saysEnded) || endsByItsState(sentences)) {
            addAll(listOf(DateKind.Renewal, DateKind.TrialEnd))
        }
        if (sentences.any(::saysPlanEnds)) add(DateKind.Renewal)
        if (fromList || saysNotBooked(title, lines)) add(DateKind.Event)
        if (fromList && !LIST_TOPIC.containsMatchIn(title)) addAll(DateKind.entries)
        // A visit is judged with its days, in [saysOff].
        addAll(leftOpen(sentences) - DateKind.Event)
    }
}

/**
 * Whether [sentence] states that a plan or a trial is over, in words for what happened, a label, or
 * what the reader did.
 */
internal fun saysEnded(sentence: String): Boolean = !endsAnOption(sentence) && saysPlanOver(sentence)

/** An option or an add-on that ended leaves the plan it belonged to. */
private fun endsAnOption(sentence: String): Boolean =
    AN_OPTION.containsMatchIn(sentence) && !A_PLAN_BY_NAME.containsMatchIn(sentence)

private val AN_OPTION = wholeWords(listOf("option", "opzione", "add-on", "\\p{L}{0,12}option", "zusatzpaket"))

private val A_PLAN_BY_NAME = wholeWords(listOf(PLAN, "vertrag"))

private fun saysPlanOver(sentence: String): Boolean =
    (!SWITCHED.containsMatchIn(sentence) && sentence.statesAny(ENDED)) ||
        OFF_LABEL.containsMatchIn(sentence) ||
        (TURNED_OFF_STEMS.any { it in sentence } && sentence.statesAny(TURNED_OFF))

/** "Status: Cancelled" alone names nothing, so the mail has to speak of a plan. */
internal fun endsByItsState(sentences: List<String>): Boolean =
    sentences.any(PLAN_STATE::matches) && sentences.any(A_PLAN::containsMatchIn)

private val PLAN_STATE =
    foldedRegex(
        """(?:status|statut|stato) ?: ?(?:cancell?ed|expired|ended|inactive|gekündigt|beendet|abgelaufen|""" +
            """resiliee?|expiree?|disdett[oa]|scadut[oa])[.!]?""",
    )

/** Which visits the mail calls off, which a sentence that gives one a new day outweighs. */
internal fun saysOff(
    title: String,
    lines: List<DateLine>,
    arrived: LocalDate,
): Taken {
    // A reason counts from the sentence before, so this one sees every sentence in its place.
    if (saysNeedsNewDay(lines.flatMap { it.sentences() })) return Taken.ALL
    val heading = if (callsOff(title)) datedSentences(title) else emptyList()
    // A line that stands twice may point at another day each time, so only whole sentences are dropped.
    val body =
        lines
            .said()
            .withTheDayPointedAt(arrived)
            .distinctBy { it.wordsAndDays }
    // The cancelled train and the one the reader was put on may run on one day, and the new one stays.
    val replaced = saysRebooked(body) && !leavesTheDayOpen(body.map { it.words })
    val off = body.filter { saysCalledOff(it.words) || leavesTheVisitOpen(it.words) }
    val calling = if (replaced) emptyList() else heading + off
    return Taken.of(callOffTheVisit(calledOffForTheReader(calling, body), title, body), arrived)
}

internal fun saysPlanEnds(sentence: String): Boolean = sentence.statesAny(PLAN_ENDS)

/**
 * Whether the [subject], or a heading that opens one of the [texts], makes the mail the minutes of a
 * meeting, whose dates are what others have to do.
 */
internal fun saysMinutes(mail: DateMail): Boolean =
    mail.subject
        .folded()
        .let { MINUTES.containsMatchIn(it) || recapsAMeeting(it) } ||
        mail.bodies.any { lines ->
            val opening = lines.firstOrNull()?.takeIf { it.text.length <= HEADING }
            val heading = opening?.folded.orEmpty()
            MINUTES.matchesAt(heading, 0) || recapsAMeeting(heading)
        }

/** A recap or a summary is minutes only of a meeting, not of an order. */
private fun recapsAMeeting(heading: String): Boolean =
    RECAP.containsMatchIn(heading) && MEETING.containsMatchIn(heading)

private val RECAP =
    Regex("""(?<![\p{L}])(?:recap|\p{L}{0,20}zusammenfassung|recapitulatif|riepilogo|riassunto)(?![\p{L}])""")
private val MEETING =
    Regex("""meeting|(?<![\p{L}])call(?![\p{L}])|stand-?up|sitzung|besprechung|versammlung|reunion|riunione""")

private const val HEADING = 80

/** "Minutes" counts where it names a record, not in "in 5 minutes". A fine's "verbale" is no record. */
private val MINUTES =
    Regex(
        """(?:(?:^|(?<=[:|] ))minutes(?![\p{L}])(?! left| to go| remaining)|""" +
            """(?<![\p{L}])(?:minutes of|(?:meeting|board|committee|agm|the|draft|our) minutes|meeting notes|""" +
            """notes from|protokoll|sitzungsprotokoll|compte[ -]rendu|proces[ -]verbal|verbale)(?![\p{L}]))""" +
            """(?! de contravention| d'infraction| di (?:accertamento|contestazione|violazione|contravvenzione))""",
    )

/** A plan's own word, which "has been cancelled" needs: an order or a flight is no plan. */
private const val PLAN =
    """(?:plan|subscription|membership|trial|renewal|contract|licen[cs]e|auto-?renew(?:al)?|\p{L}{0,20}abo|""" +
        """abonnement|mitgliedschaft|abbonamento|essai)"""

/** A name of up to three words between a plan's word and the rest. */
private const val NAME = """(?: [^ .,;:!?]{1,20}){0,3}?"""

/** "Your Basic plan has been cancelled and replaced by Pro" goes on as Pro. */
private val SWITCHED =
    wholeWords(
        listOf("replaced", "switched", "upgraded", "downgraded", "ersetzt", "gewechselt", "remplacée?") +
            listOf("sostituit[ao]", "passée? à"),
    )
private val ENDED =
    wholeWords(
        listOf("will not renew", "won't renew", "will not be renewed", "no longer renews?") +
            listOf("(?:will not|won't|does not|doesn't) auto[- ]?renew") +
            listOf("$PLAN$NAME (?:(?:has|have)(?: now)? been|was|is(?: now)?) cancell?ed") +
            listOf("(?:subscription|membership|trial) cancell?ed") +
            listOf("wurde gekündigt", "wird nicht verlängert", "ist gekündigt") +
            listOf("$PLAN$NAME (?:wurde|ist) (?:storniert|beendet)") +
            listOf("a(?: \\p{L}{1,14})? été résiliée?", "ne sera pas renouvelée?", "non si rinnoverà") +
            listOf("abonnement$NAME a(?: \\p{L}{1,14})? été annulé", "è stat[ao] disdett[ao]") +
            listOf("abbonamento$NAME è stato (?:annullato|disdetto)") +
            listOf("plan status ?: ?(?:expired|cancell?ed|ended|inactive)") +
            listOf("(?:subscription|membership|trial|contract)(?: status)? ?: ?(?:expired|cancell?ed|ended)") +
            listOf("(?:abo|abonnement|vertrag)(?:status)? ?: ?(?:gekündigt|beendet|abgelaufen|storniert)") +
            listOf("abonnement ?: ?(?:résilié|expiré|annulé)", "abbonamento ?: ?(?:disdetto|scaduto|annullato)"),
    )

/** Parts of the words below, which most sentences do not hold. */
private val TURNED_OFF_STEMS =
    listOf("cancel", "auto", "kundig", "kuendig", "resili", "desactiv", "disdett", "disattiv", "annul", "see you go")

/** How an automatic renewal is named, and how it is said to be off. */
private const val RENEWAL =
    """(?:auto[- ]?renew(?:al)?|automatic renewal|automatische verlängerung|renouvellement automatique|""" +
        """rinnovo automatico)"""
private const val OFF = """(?:off|no|disabled|aus|nein|deaktiviert|ausgeschaltet|désactivé|non|disattivato)"""

/** "Auto-renewal: Off", as a label or a whole line. */
private val OFF_LABEL =
    Regex(
        wholeWords(listOf("$RENEWAL ?[:|] ?$OFF")).pattern + """(?=[.!]?$)|^""" +
            wholeWords(listOf("$RENEWAL $OFF")).pattern + """[.!]?$""",
    )

/** "You've turned off auto-renew", "we've received your cancellation". */
private val TURNED_OFF =
    wholeWords(
        listOf("you(?:'ve| have)? cancell?ed$NOT_AN_ORDER") +
            listOf("we(?:'ve| have)? received your cancellation$NOT_AN_ORDER") +
            listOf("sorry to see you go") +
            listOf("we(?:'ve| have)? cancell?ed your$NAME (?:plan|subscription|membership|trial|contract)") +
            listOf(
                "you(?:'ve| have)? (?:turned off|disabled|switched off) (?:auto[- ]?renew(?:al)?|automatic renewal)",
            ) +
            listOf("(?:auto[- ]?renew(?:al)?|automatic renewal) (?:is|has been)(?: now)? (?:turned |switched )?off") +
            listOf("(?:auto[- ]?renew(?:al)?|automatic renewal) (?:is|has been)(?: now)? disabled") +
            listOf("wir haben (?:deine|ihre) kündigung (?:erhalten|bestätigt)") +
            listOf("(?:deine|ihre) kündigung ist(?: bei uns)? eingegangen") +
            listOf("(?:du hast|sie haben) (?:dein|ihr)(?:e[mn]?)?$NAME $GERMAN_PLAN$NAME gekündigt") +
            listOf("(?:hai|ha|avete) (?:disdetto|annullato|cancellato) (?:il )?(?:tuo|suo|vostro)$NAME abbonamento") +
            listOf("automatische verlängerung(?: ist| wurde)?(?: nun)? (?:ausgeschaltet|deaktiviert|aus)") +
            listOf("(?:vous avez|tu as) résilié", "(?:vous avez|tu as) désactivé le renouvellement") +
            listOf("renouvellement automatique(?: est| a été)? désactivé") +
            listOf("abbiamo ricevuto la (?:tua|sua) disdetta", "hai disattivato il rinnovo") +
            listOf("rinnovo automatico(?: è| è stato)? disattivato") +
            // The noun, with what says that it happened.
            listOf("(?:confirm(?:s|ed|ing)?|confirmation of|processed) your cancellation$NOT_AN_ORDER") +
            listOf("your cancellation (?:is|has been) (?:confirmed|processed)") +
            listOf("cancell?ation confirmation (?:for|of) (?:your|the) (?:plan|subscription|membership|trial)") +
            listOf("(?:wir bestätigen|hiermit bestätigen wir)$NAME kündigung", "kündigungsbestätigung") +
            listOf("kündigung$NAME (?:bestätigt|erhalten|vorgemerkt)", "bestätigung (?:deiner|ihrer) kündigung") +
            listOf("wir haben (?:dein|ihr)e?$NAME (?:\\p{L}{0,20}abo|abonnement|mitgliedschaft|vertrag) gekündigt") +
            listOf("(?:pris(?: bien)? en compte|confirmons|enregistré|bien reçu)$NAME résiliation") +
            listOf("résiliation$NAME (?:a(?: bien)? été|est(?: bien)?) (?:prise en compte|confirmée|enregistrée)") +
            listOf(
                "confirmation de (?:la |votre )?résiliation",
                "nous avons (?:résilié|annulé) votre$NAME abonnement",
            ) +
            listOf("(?:confermiamo|abbiamo registrato|abbiamo ricevuto)$NAME disdetta") +
            listOf("disdetta$NAME (?:confermata|registrata)", "conferma (?:di|della) disdetta") +
            listOf("abbiamo (?:annullato|disdetto) (?:il )?(?:tuo|suo)$NAME abbonamento"),
    )

/** "You cancelled your order" ends no plan. */
private const val NOT_AN_ORDER =
    """(?! (?:of )?(?:your|the|this|that|an?|my) (?:[^ .,;:!?]{1,20} ){0,2}?""" +
        """(?:order|booking|reservation|appointment|delivery|payment|ride|trip|flight|tickets?|item|lesson|class)""" +
        """(?![\p{L}])(?! (?:plan|subscription|membership|pass)))"""

private const val GERMAN_PLAN = """(?:\p{L}{0,20}abo|abonnement|mitgliedschaft|vertrag)"""

/** "Your plan ends on 29 January" names no renewal; a trial that ends is its own kind. */
private val PLAN_ENDS =
    Regex(
        """(?<![\p{L}])(?:plan|subscription|membership|contract|licen[cs]e|abo|abonnement|vertrag|mitgliedschaft|""" +
            """lizenz|tarif)(?: [^ ]{1,20}){0,2} (?:ends on|will end on|endet am)(?![\p{L}])""",
    )

/** What a list's mail must speak of in its subject to give a deadline. */
internal val LIST_TOPIC =
    wholeWords(
        listOf("bills?", "invoices?", "statements?", "payments?", "renewals?", "renews?", "subscriptions?") +
            listOf("memberships?", "trial", "\\p{L}{0,20}rechnung(?:en)?", "\\p{L}{0,20}abrechnung(?:en)?") +
            listOf("kontoauszug", "\\p{L}{0,20}zahlung(?:en)?", "\\p{L}{0,20}verlängerung", "verlängert") +
            listOf("\\p{L}{0,20}abo", "\\p{L}{0,20}abonnement", "mitgliedschaft", "testphase", "testzeitraum") +
            listOf("probeabo", "zahlungserinnerung", "mahnung", "factures?", "relevé", "paiements?") +
            listOf("renouvellement", "adhésion", "essai", "fattur[ae]", "bollett[ae]", "estratto conto") +
            listOf("pagament[oi]", "rinnovo", "abbonamento", "iscrizione", "prova gratuita"),
    )
