package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

private val RENEWS =
    overlappingWords(
        listOf("renews", "will renew", "will automatically renew", "renewal date", "next renewal") +
            listOf("will be renewed", "will be automatically renewed", "will automatically be renewed") +
            listOf("next billing date", "next payment", "next payment date", "next charge", "will be charged") +
            listOf("will be billed", "renews automatically", "will renew automatically") +
            listOf("erneuert sich am", "verlängerungsdatum", "nächste verlängerung", "nächste abbuchung") +
            listOf("nächste zahlung", "nächste abrechnung", "nächster abrechnungstermin") +
            listOf("se renouvelle(?: automatiquement)? le", "se renouvellera(?: automatiquement)? le") +
            listOf("sera(?: automatiquement)? renouvelée?(?: automatiquement)? le") +
            listOf("date de renouvellement", "prochain renouvellement", "prochain prélèvement") +
            listOf("prochain paiement", "prochaine facturation") +
            listOf("si rinnova(?: automaticamente)? il", "si rinnoverà(?: automaticamente)? il") +
            listOf("sarà(?: automaticamente)? rinnovat[oa](?: automaticamente)? il") +
            listOf("verrà(?: automaticamente)? rinnovat[oa](?: automaticamente)? il") +
            listOf("data di rinnovo", "prossimo rinnovo", "prossimo addebito", "prossimo pagamento"),
    )

/** German puts words between: "verlängert sich automatisch um ein weiteres Jahr am". */
private val EXTENDS = overlappingWords(listOf("verlängert sich"))
private val ON = overlappingWords(listOf("am"))

/** With these between, "am" names when to cancel, not when it renews. */
private val CONDITION =
    Regex(
        """,|(?<![\p{L}])(?:wenn|falls|sofern|nicht|bis|ausser|außer|kue?ndigen|kue?ndigst|kue?ndigt)(?![\p{L}])""" +
            "|$TERM_PATTERN",
    )

private val AFTER =
    overlappingWords(
        listOf("will renew", "will automatically renew", "renews", "we will charge", "you will be charged") +
            listOf("verlängert", "erneuert", "sera renouvelée?", "se renouvellera", "se renouvelle") +
            listOf("si rinnova", "si rinnoverà", "verrà rinnovat[oa]"),
    )

/** Mail has to speak of something that renews for a renewal date to count. */
internal val SUBSCRIPTION =
    wholeWords(
        listOf(
            "subscriptions?",
            "subscrib(?:ed|ing)",
            "plans?",
            "memberships?",
            "licences?",
            "licenses?",
            "contracts?",
            "renewals?",
        ) +
            listOf("\\p{L}{0,20}abos?", "\\p{L}{0,20}abonnements?", "\\p{L}{0,20}mitgliedschaft") +
            listOf("\\p{L}{0,20}tarif", "\\p{L}{0,20}vertrag(?:es|s)?", "\\p{L}{0,20}lizenz") +
            listOf("\\p{L}{0,20}verlängerung", "formule", "adhésion", "contrat") +
            listOf("abbonamento", "piano", "iscrizione", "contratto", "rinnovo"),
    )

/** The phrases on this line that a renewal date may follow. */
internal fun DateLine.renewalCues(): List<Cue> =
    cues(DateKind.Renewal, RENEWS) + spanCues(DateKind.Renewal, EXTENDS, ON, MOST_BETWEEN, CONDITION)

/** The phrases on this line that a renewal date may stand before. */
internal fun DateLine.renewalAfterCues(): List<Cue> = cues(DateKind.Renewal, AFTER)

private const val MOST_BETWEEN = 8
