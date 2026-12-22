package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.wholeWords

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
    val sentences = lines.flatMap { it.sentences() }
    val folded = lines.map { it.folded }
    return buildSet {
        val paid = saysPaid(title, sentences, folded.joinToString(" "), dueAhead)
        if (paid || saysBillOff(title, sentences, folded)) add(DateKind.Due)
        if (sentences.any(::saysEnded)) addAll(listOf(DateKind.Renewal, DateKind.TrialEnd))
        if (sentences.any(::saysPlanEnds)) add(DateKind.Renewal)
        if (fromList || saysNotBooked(title, lines)) add(DateKind.Event)
        if (fromList && !LIST_TOPIC.containsMatchIn(title)) addAll(DateKind.entries)
    }
}

/**
 * Whether [sentence] says that a plan or a trial is over. What the reader did, or what was done for
 * them, is news whatever else the sentence says, unless it is only supposed.
 */
internal fun saysEnded(sentence: String): Boolean =
    (ENDED.containsMatchIn(sentence) && !SWITCHED.containsMatchIn(sentence) && !isHouseRule(sentence)) ||
        OFF_LABEL.containsMatchIn(sentence) ||
        (
            TURNED_OFF_STEMS.any { it in sentence } &&
                TURNED_OFF.containsMatchIn(sentence) &&
                !isHypothetical(sentence) &&
                !AFTERWARDS.containsMatchIn(sentence)
        )

/** Whether the mail calls a visit off, which a sentence that gives it a new day outweighs. */
internal fun saysOff(
    title: String,
    lines: List<DateLine>,
): Boolean =
    callsOff(title) ||
        lines.flatMap { it.sentences() }.let { it.any(::saysCalledOff) || saysNeedsNewDay(it) }

internal fun saysPlanEnds(sentence: String): Boolean = PLAN_ENDS.containsMatchIn(sentence) && !isHypothetical(sentence)

/**
 * Whether the [subject], or a heading that opens one of the [texts], makes the mail the minutes of a
 * meeting, whose dates are what others have to do.
 */
internal fun saysMinutes(
    subject: String,
    texts: List<String>,
): Boolean =
    subject.partRead().folded().let { MINUTES.containsMatchIn(it) || recapsAMeeting(it) } ||
        texts.any { text ->
            val opening =
                text
                    .lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
            val heading = opening.takeIf { it.length <= HEADING }.orEmpty().folded()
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

/** A sentence with one of these says what would happen, not what did. */
internal val IN_CASE =
    Regex(
        wholeWords(
            listOf("if", "unless", "in case", "in the event", "should you", "should your", "were to") +
                listOf("provided (?:that|your|the|you)", "falls", "sofern", "sollten?", "wenn", "im falle?") +
                listOf("für den fall", "dans le cas où", "au cas où", "en cas de", "nel caso", "in caso di") +
                listOf("qualora"),
        ).pattern +
            // "Should the show be cancelled", and not "you should get a refund".
            """|(?:^|[,;] )should (?:the|this|there|it|any) |^were (?:your|the|this) |""" +
            // French "si" and Italian "se" are also other words, so only what follows tells.
            """(?<![\p{L}])(?:si (?:vous|votre|vos|tu|ton|ta|le|la|les|l'|un|une|des|nous|notre|ce|cette|ces|""" +
            """je|mon|ma|elle)|s'ils?(?! (?:vous|te) plait)|se (?:il|lo|la|i|gli|le|l'|un|uno|una|non|per|hai|ha|""" +
            """avete|vuoi|vuole|volete|dovesse|dovessi|doveste|viene|venisse|e|fosse|il tuo|il suo|questo|""" +
            """questa|tu|lei))(?![\p{L}])""",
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
            listOf("abbonamento$NAME è stato (?:annullato|disdetto)"),
    )

/** Parts of the words below, which most sentences do not hold. */
private val TURNED_OFF_STEMS =
    listOf("cancel", "auto", "kundig", "kuendig", "resili", "desactiv", "disdett", "disattiv", "annul")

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
        listOf("you(?:'ve| have)? cancell?ed", "we(?:'ve| have)? received your cancellation") +
            listOf("we(?:'ve| have)? cancell?ed your$NAME (?:plan|subscription|membership|trial|contract)") +
            listOf(
                "you(?:'ve| have)? (?:turned off|disabled|switched off) (?:auto[- ]?renew(?:al)?|automatic renewal)",
            ) +
            listOf("(?:auto[- ]?renew(?:al)?|automatic renewal) (?:is|has been)(?: now)? (?:turned |switched )?off") +
            listOf("(?:auto[- ]?renew(?:al)?|automatic renewal) (?:is|has been)(?: now)? disabled") +
            listOf("wir haben (?:deine|ihre) kündigung (?:erhalten|bestätigt)") +
            listOf("(?:deine|ihre) kündigung ist(?: bei uns)? eingegangen") +
            listOf(
                "(?:du hast|sie haben) (?:dein|ihr)e? (?:\\p{L}{0,20}abo|abonnement|mitgliedschaft|vertrag) gekündigt",
            ) +
            listOf("automatische verlängerung(?: ist| wurde)?(?: nun)? (?:ausgeschaltet|deaktiviert|aus)") +
            listOf("(?:vous avez|tu as) résilié", "(?:vous avez|tu as) désactivé le renouvellement") +
            listOf("renouvellement automatique(?: est| a été)? désactivé") +
            listOf("abbiamo ricevuto la (?:tua|sua) disdetta", "hai disattivato il rinnovo") +
            listOf("rinnovo automatico(?: è| è stato)? disattivato") +
            // The noun, with what says that it happened.
            listOf("(?:confirm(?:s|ed|ing)?|confirmation of|processed) your cancellation") +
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

/** "After you've cancelled, you keep access" says what would follow. */
private val AFTERWARDS = wholeWords(listOf("after you", "before you", "bevor du", "bevor sie", "après avoir"))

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
