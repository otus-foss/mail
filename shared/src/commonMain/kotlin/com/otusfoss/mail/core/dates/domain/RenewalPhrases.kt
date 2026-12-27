package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

/** A phrase that says "renew" itself needs no other word in the mail. */
private val RENEWS =
    overlappingWords(
        listOf("renews", "will renew", "will automatically renew", "is set to renew", "renewal date", "next renewal") +
            listOf("will be renewed", "will be automatically renewed", "will automatically be renewed") +
            listOf("auto-renews", "will auto-renew", "is set to auto-renew", "will be auto-renewed") +
            listOf("erneuert sich am", "verlängerungsdatum", "nächste verlängerung") +
            listOf("se renouvelle(?: automatiquement)? le", "se renouvellera(?: automatiquement)? le") +
            listOf("sera(?: automatiquement)? renouvelée?(?: automatiquement)? le") +
            listOf("date de renouvellement", "prochain renouvellement") +
            listOf("si rinnova(?: automaticamente)? il", "si rinnoverà(?: automaticamente)? il") +
            listOf("sarà(?: automaticamente)? rinnovat[oa](?: automaticamente)? il") +
            listOf("verrà(?: automaticamente)? rinnovat[oa](?: automaticamente)? il") +
            listOf("data di rinnovo", "prossimo rinnovo", "rinnovo automatico", "due for renewal on") +
            listOf("(?:sera|est) reconduite?(?: tacitement| automatiquement)? le") +
            listOf("arrive à échéance de renouvellement le"),
    )

/** With a colon only: "Die Verlängerung am 8. Februar hat geklappt" tells what was. */
private val WITH_COLON = overlappingWords(listOf("verlängerung am"))

/** A phrase about a charge: many things are charged, so the mail has to speak of a subscription. */
private val CHARGES =
    overlappingWords(
        listOf("next billing date", "next bill date", "next payment", "next payment date", "next charge") +
            listOf("will be charged", "will be billed", "nächste abbuchung", "nächste zahlung") +
            listOf("nächste abrechnung", "nächster abrechnungstermin", "nächstes abrechnungsdatum") +
            listOf("prochain prélèvement", "prochain paiement", "prochaine facturation") +
            listOf("prossimo addebito", "prossimo pagamento", "will continue on") +
            listOf("rolls over on", "will roll over on", "wird automatisch (?:weitergeführt|fortgesetzt) am") +
            listOf("nächste zahlung für (?:dein|ihr|das) \\p{L}{1,20}"),
    )

/** "Your next payment of $9 for your subscription is on". */
private val NEXT_CHARGE = overlappingWords(listOf("next payment", "next charge"))
private val IS_ON = overlappingWords(listOf("is on", "will be on"))

/** "We'll charge your card $9 for your plan on". */
private val WILL_CHARGE =
    overlappingWords(
        listOf("we'll charge", "we will charge", "we'll bill", "we will bill", "wir belasten", "nous débiterons") +
            listOf("nous prélèverons", "addebiteremo"),
    )
private val CHARGE_DAY = overlappingWords(listOf("on", "am", "le", "il"))
private const val MOST_CHARGED = 8

/** "steht am 20.02. zur Verlängerung an". */
private val STANDS = overlappingWords(listOf("steht am"))
private val FOR_RENEWAL = foldedRegex(""" zur (?:verlängerung|erneuerung) an(?![\p{L}])""")

/** German puts words between: "verlängert sich automatisch um ein weiteres Jahr am". */
private val EXTENDS = overlappingWords(listOf("verlängert sich"))
private val ON = overlappingWords(listOf("am", "zum"))

/** With these between, "am" names when to cancel, not when it renews. */
private val CONDITION =
    Regex(
        """,|(?<![\p{L}])(?:wenn|falls|sofern|nicht|bis|ausser|außer|kue?ndigen|kue?ndigst|kue?ndigt)(?![\p{L}])""" +
            "|$TERM_PATTERN",
    )

private val RENEWS_AFTER =
    overlappingWords(
        listOf("will renew", "will automatically renew", "is set to renew", "renews") +
            listOf("auto-renews", "will auto-renew") +
            listOf("sera renouvelée?", "se renouvellera", "se renouvelle") +
            listOf("si rinnova", "si rinnoverà", "verrà rinnovat[oa]"),
    )

/** A bare "verlängert" also means "extended", so it needs what a charge needs. */
private val CHARGES_AFTER =
    overlappingWords(listOf("we will charge", "you will be charged", "verlängert", "erneuert"))

/** Words that only a subscription has. */
internal val SUBSCRIPTION =
    wholeWords(
        listOf("subscriptions?", "subscrib(?:ed|ing)", "memberships?", "renewals?", "\\p{L}{0,20}abos?") +
            listOf("\\p{L}{0,20}abonnements?", "\\p{L}{0,20}mitgliedschaft", "\\p{L}{0,20}verlängerung") +
            listOf("adhésion", "abbonamento", "iscrizione", "rinnovo"),
    )

/** Words a subscription shares with other things, which count only close by. */
private val LOOSE =
    wholeWords(
        listOf("plans?", "licences?", "licenses?", "contracts?", "\\p{L}{0,20}tarif", "\\p{L}{0,20}lizenz") +
            listOf("\\p{L}{0,20}vertrag(?:es|s)?", "formule", "contrat", "contratto", "piano"),
    )
private val NO_PLAN = wholeWords(listOf("rate plan", "any plans?"))

/** Whether a plan or a contract is spoken of in [words]; a rate plan and any plans are neither. */
internal fun speaksOfAPlan(words: String): Boolean = LOOSE.containsMatchIn(NO_PLAN.replace(words, " "))

/** "Ihr Abo verlängert sich am 29.01.2027 nicht mehr": German puts its "not" last, but before a condition. */
internal fun saysItWillNotExtend(sentence: String): Boolean = NOT_EXTENDED.containsMatchIn(sentence)

/** As news that takes the renewal of an older mail back. With "sondern" the plan goes on another way. */
internal fun statesItExtendsNoMore(sentence: String): Boolean =
    "sondern" !in sentence && sentence.statesAny(NOT_EXTENDED)

private val NOT_EXTENDED =
    foldedRegex(
        """(?<![\p{L}])(?:verlängert|erneuert) sich""" +
            """(?:(?! (?:wenn|falls|sofern|ausser|bis)(?![\p{L}]))[^,;!?]){0,80}? nicht(?![\p{L}])""" +
            """(?!,? (?:wenn|falls|sofern|nur)(?![\p{L}]))""",
    )

/** The phrases on this line that a renewal date may follow. */
internal fun DateLine.renewalCues(): List<Cue> =
    cues(DateKind.Renewal, RENEWS) +
        places(WITH_COLON).filter { hasColonAfter(it) }.map { Cue(DateKind.Renewal, it) } +
        cues(DateKind.Renewal, CHARGES, Need.Subscription) +
        cues(DateKind.Renewal, STANDS, follows = FOR_RENEWAL) +
        (
            spanCues(DateKind.Renewal, NEXT_CHARGE, IS_ON, MOST_BETWEEN, OTHER_CHARGE) +
                spanCues(DateKind.Renewal, WILL_CHARGE, CHARGE_DAY, MOST_CHARGED, OTHER_CHARGE)
        ).map {
            it.copy(need = Need.Subscription)
        } +
        spanCues(DateKind.Renewal, EXTENDS, ON, MOST_BETWEEN, CONDITION)

/** The phrases on this line that a renewal date may stand before. */
internal fun DateLine.renewalAfterCues(): List<Cue> =
    cues(DateKind.Renewal, RENEWS_AFTER) + cues(DateKind.Renewal, CHARGES_AFTER, Need.Subscription)

private const val MOST_BETWEEN = 8
private val OTHER_CHARGE = Regex("""[,;:]""")
