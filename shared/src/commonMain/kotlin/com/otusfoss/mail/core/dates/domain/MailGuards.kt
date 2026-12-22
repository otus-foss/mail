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
        if (fromList) add(DateKind.Event)
        if (fromList && !LIST_TOPIC.containsMatchIn(title)) addAll(DateKind.entries)
    }
}

/**
 * Whether [sentence] says that a plan or a trial is over. What the reader did, or what was done for
 * them, is news whatever else the sentence says, unless it is only supposed.
 */
internal fun saysEnded(sentence: String): Boolean =
    (ENDED.containsMatchIn(sentence) && !isHouseRule(sentence)) ||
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
): Boolean = callsOff(title) || lines.any { it.sentences().any(::saysCalledOff) }

internal fun saysPlanEnds(sentence: String): Boolean = PLAN_ENDS.containsMatchIn(sentence) && !isHypothetical(sentence)

/**
 * Whether the [subject], or a heading that opens one of the [texts], makes the mail the minutes of a
 * meeting, whose dates are what others have to do.
 */
internal fun saysMinutes(
    subject: String,
    texts: List<String>,
): Boolean =
    MINUTES.containsMatchIn(subject.partRead().folded()) ||
        texts.any { text ->
            val opening =
                text
                    .lineSequence()
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
            opening.length <= HEADING && MINUTES.matchesAt(opening.folded(), 0)
        }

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
    wholeWords(
        listOf("if", "unless", "in case", "should you", "should your", "falls", "sofern", "sollten?", "wenn") +
            listOf("si vous", "si votre", "se hai", "se ha", "se avete", "se la", "se il", "qualora"),
    )
private val ENDED =
    wholeWords(
        listOf("will not renew", "won't renew", "will not be renewed", "no longer renews?") +
            listOf("(?:has|have) been cancell?ed", "wurde gekündigt", "wird nicht verlängert", "ist gekündigt") +
            listOf("(?:your|the) (?:plan|subscription|membership|trial) is(?: now)? cancell?ed") +
            listOf(
                "a(?: \\p{L}{1,14})? été résiliée?",
                "ne sera pas renouvelée?",
                "è stat[ao] disdett[ao]",
                "non si rinnoverà",
            ),
    )

/** Parts of the words below, which most sentences do not hold. */
private val TURNED_OFF_STEMS =
    listOf("cancel", "auto", "kundig", "kuendig", "resili", "desactiv", "disdett", "disattiv")

/** "You've turned off auto-renew", "we've received your cancellation". */
private val TURNED_OFF =
    wholeWords(
        listOf("you(?:'ve| have)? cancell?ed", "we(?:'ve| have)? received your cancellation") +
            listOf("we(?:'ve| have)? cancell?ed your(?: [^ ]{1,20})? (?:plan|subscription|membership|trial|contract)") +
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
            listOf("rinnovo automatico(?: è| è stato)? disattivato"),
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
