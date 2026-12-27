package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate

/*
 * A conversation never shows a date that may be gone. So a later mail's sentence with a word for
 * calling off or moving takes the visit back, also in a form that no other rule knows, unless
 * something shows that it leaves the visit. A mail's own date does not ask here.
 */

/** Whether the folded [sentence], news from the sender, may say that the visit is off or moved. */
internal fun mayBeOff(sentence: String): Boolean =
    callsItOff(sentence) ||
        saysTheDayFails(sentence) ||
        (
            (saysDoesNotHappen(sentence) || DROPS_OUT.containsMatchIn(sentence)) && namesADay(sentence) &&
                !leavesTheVisit(sentence)
        ) ||
        (saysTheServiceIsOff(sentence) && !isNoNews(sentence) && !isAboutAnother(sentence)) ||
        (callsOffTheWholeDay(sentence) && !isNoNews(sentence) && !ANOTHERS.containsMatchIn(sentence)) ||
        isClosedThen(sentence)

private fun namesADay(sentence: String): Boolean = A_DAY.containsMatchIn(withEachDaySpoken(sentence))

private val A_DAY = foldedRegex("""(?<![\p{L}])$NAMED_DAY(?![\p{L}])""")

private fun callsItOff(sentence: String): Boolean {
    // "Nothing more for you to do" denies nothing of what was done.
    val news = MAY_BE_DONE.replace(PLACE_MOVED.replace(FEE_OFF.replace(sentence, " "), " "), " ")
    val words = NOTHING_LEFT_TO_DO.replace(news, "")
    return CALLING.containsMatchIn(words) &&
        (BY_THE_SENDER.containsMatchIn(words) || DONE.containsMatchIn(words)) &&
        !leavesTheVisit(words)
}

/** The days that [sentences] give up for another: "I've put you down for 18 instead of 11 February". */
internal fun daysGivenUp(
    sentences: List<Said>,
    arrived: LocalDate,
): List<LocalDate> =
    sentences
        .map { sentence -> sentence to sentence.days.filter { IN_ITS_PLACE.containsMatchIn(it.lead) } }
        .filterNot { (said, days) -> days.isEmpty() || said.words.isSupposed() || AN_OFFER.containsMatchIn(said.words) }
        .flatMap { it.second }
        .flatMap { daysNamed(it.date, arrived).orEmpty() }

private val IN_ITS_PLACE =
    foldedRegex(
        """(?<![\p{L}])(?:instead of|rather than|statt(?: am)?|nicht mehr(?: am)?|au lieu du|(?:et )?non plus le|""" +
            """(?:e )?non più (?:il|l')|invece (?:del |dell'))(?: \p{L}{2,12},?)? ?$""",
    )

private fun leavesTheVisit(sentence: String): Boolean = isNoNews(sentence) || isOfSomethingElse(sentence)

/** A rule, a condition, an offer, a possibility, a denial or a question. */
private fun isNoNews(sentence: String): Boolean =
    sentence.isSupposed() ||
        sentence.endsWith('?') ||
        isARule(sentence) ||
        NOT_THIS_ONE.containsMatchIn(sentence) ||
        FOR_EVERY_ONE.containsMatchIn(sentence) ||
        DENIED.containsMatchIn(sentence) ||
        NEGATED.containsMatchIn(sentence) ||
        MAYBE.containsMatchIn(sentence) ||
        NOT_AT_ALL.containsMatchIn(FALLS_THROUGH.replace(sentence, "")) ||
        sentence.split(',', ':').any { CALLING.containsMatchIn(it) && AN_OFFER.containsMatchIn(it) }

internal fun isOfSomethingElse(sentence: String): Boolean =
    ANOTHERS.containsMatchIn(sentence) ||
        isOnlyAFailure(sentence) ||
        isAboutAnother(sentence) ||
        OWN_NEWS.containsMatchIn(sentence) ||
        A_PLAN.containsMatchIn(sentence) ||
        callsOffWhatIsOwed(sentence) ||
        namesAnotherThing(sentence)

/** "Leider muss die Stunde am 12. Mai ausfallen." */
private const val MUST_FALL_OUT =
    """(?:muss|müssen|mussten?)(?! sie(?![\p{L}]))(?=(?:(?! nicht )$SAME_SENTENCE){0,60}? ausfallen(?![\p{L}]))"""

/** "Merci d'avance", "dix minutes en avance": the noun, which moves nothing. */
private const val NOT_THE_NOUN = """(?<!(?:d'|l'|en |par ))"""

internal const val CALL_WORDS =
    """(?:cancel(?:led|ed|ling|ing)?|released|postpon(?:e|ed|ing)|reschedul(?:e|ed|ing)|""" +
        """rearrang(?:e|ed|ing)|""" +
        """call(?:ed|ing)?(?=[^.!?]{0,30}? off(?![\p{L}])| (?:your|our|the)$SAME_SENTENCE{0,60}? off$ENDS_HERE)|""" +
        """mov(?:e|ed|ing)(?! house| with the| on to| in(?![\p{L}]))|""" +
        """(?:is|are)(?: now)? off(?! (?:sick|ill|work|duty|today|on|for|until))|""" +
        """abgesagt|absagen|abzusagen|""" +
        """sagen?(?=[^.!?]{0,60}? ab(?![\p{L}])|$SAME_SENTENCE{0,60}? ab$ENDS_HERE)|storniert|stornieren|""" +
        """annulliert|gestrichen|gelöscht|verschoben|verschiebe[n]?|verlegt|verlege[n]?|""" +
        """wird(?: \p{L}{1,14}){0,4}? nichts|(?:push(?:ed|ing)?|put)(?=$SAME_SENTENCE{0,60}? back(?![\p{L}]))|""" +
        """(?:schieben|geschoben)(?! sie)|""" +
        """(?:fällt|fallen)(?=$SAME_SENTENCE{0,60}? aus(?![\p{L}]))(?!$SAME_SENTENCE{0,60}? $TURNS_OUT aus)|""" +
        """$MUST_FALL_OUT|""" +
        """(?:findet|finden)(?=$SAME_SENTENCE{0,60}? nicht(?: mehr)? statt(?![\p{L}]))|""" +
        """put off|deferred|vertag(?:en|t)|auf(?:zu)?schieben|aufgeschoben|abgeblasen|""" +
        """repouss(?:é|ée|és|er|ons)|posticip(?:are|iamo|at[oaie])|slitta(?:re|no)?|""" +
        """annul(?:é|ée|és|ées|er|ons)|report(?:é|ée|és|er|ons)|déplac(?:é|ée|és|er|ons)|""" +
        """décal(?:é|ée|és|er|ons)|supprim(?:é|ée|és|ées|er|ons)|suspendue?s?|suspended|${NOT_THE_NOUN}avancée?|""" +
        """ausgesetzt|sospes[oaie]|cancellat[oaie]|annullat[oaie]|annullare|annulliamo|annullo|disdett[oaie]|""" +
        """disdire|disdico|""" +
        """rimand(?:are|iamo|o|at[oaie])|rinvi(?:are|amo|o|at[oaie])|spost(?:are|iamo|o|at[oaie])|""" +
        """anticip(?:are|iamo|at[oaie])|salta(?:no)?)"""

internal val CALLING = foldedRegex("""(?<![\p{L}])$CALL_WORDS(?![\p{L}])""")

private val NOTHING_LEFT_TO_DO =
    foldedRegex(
        """,? (?:(?:so|and|also|donc|quindi|und) )?(?:(?:there(?:'s| is) )?nothing (?:(?:more|else|further) )?""" +
            """(?:for you )?(?:to do|you need to do)|you (?:needn't|don't need to|do not need to|don't have to) """ +
            """do (?:anything|a thing)(?: else)?|(?:ihr|sie|du) (?:müsst|müssen|musst|braucht|brauchen|brauchst) """ +
            """(?:sonst )?nichts(?: weiter| mehr)? (?:zu )?(?:tun|unternehmen)|""" +
            """(?:vous n'avez|tu n'as) (?:plus )?rien(?: d'autre)? à faire|aucune démarche(?: de votre part)?|""" +
            """(?:lei )?non (?:deve|dovete|devi) fare (?:più )?(?:nulla|niente|altro))""",
    )

/** "Wir müssen den Termin nicht absagen", "we haven't had to cancel". */
private val NEGATED =
    foldedRegex(
        """(?:(?<![\p{L}])(?:not|never|nicht|nie|pas|non)|n't)(?: [\p{L}']{1,14}){0,2}? """ +
            """$CALL_WORDS(?![\p{L}])""",
    )

private val MAYBE =
    foldedRegex(
        """(?<![\p{L}])(?:might|$MAY_VERB|could|könnten?|vielleicht|pourrions|pourrait|peut-être|potremmo|forse|""" +
            """si quelque|se qualcosa)""" +
            """(?![\p{L}])""",
    )

/** "All cancelled appointments are charged", "we cancel appointments that are not confirmed". */
private val FOR_EVERY_ONE =
    foldedRegex(
        """(?<![\p{L}])(?:(?:all|any|alle|jede[rs]?|tous les|toutes les|tutti gli) """ +
            """(?:cancell?ed|missed|abgesagten?|stornierten?|rendez-vous|appuntamenti)|""" +
            """(?:appointments|bookings) (?:that|which))(?![\p{L}])""" +
            // "Tutti gli appuntamenti di martedì" are those of one day, and no rule.
            """(?! (?:di|du|de|am|vom|on|for) $NAMED_DAY)""",
    )

internal val BY_THE_SENDER =
    foldedRegex(
        """(?<![\p{L}])(?:j'(?=\p{L})|(?:i|i'm|i've|i'd|we|we're|we've|ich|wir|je|nous|""" +
            """devo|dobbiamo|preferisco|tocca|""" +
            """abbiamo|ho|dovremo|potremmo|potrei|annullo|disdico|rimando|rinvio|sposto|spostiamo|""" +
            """rimandiamo|annulliamo|rinviamo|""" +
            """anticipiamo)(?![\p{L}]))""",
    )

private const val AUXILIARY =
    """(?:has|have|had|was|were|is|are|been|got|consider|ist|sind|wurde|wurden|habe|haben|hat|été|est|sont|è|sono|""" +
        """stat[oaie])"""

private const val PARTICIPLE =
    """(?:cancell?ed|released|postponed|rescheduled|moved|called off|""" +
        """abgesagt|storniert|annulliert|gestrichen|gelöscht|""" +
        """verschoben|verlegt|vertagt|aufgeschoben|abgeblasen|put off|deferred|repoussée?s?|annulée?s?|""" +
        """reportée?s?|déplacée?s?|décalée?s?|supprimée?s?|${NOT_THE_NOUN}avancée?s?|""" +
        """suspendue?s?|suspended|ausgesetzt|sospes[oaie]|cancellat[oaie]|annullat[oaie]|disdett[oaie]|""" +
        """rimandat[oaie]|rinviat[oaie]|spostat[oaie]|anticipat[oaie])"""

/** The thing done, or a word that is news by itself. */
private val DONE =
    foldedRegex(
        """(?<![\p{L}])(?:$AUXILIARY(?:(?! $PERMITS) (?:[^ .!?]|(?<=\d)\.){1,20}){0,10}? $PARTICIPLE|""" +
            """$PARTICIPLE(?: [^ .!?]{1,20}){0,3}? $AUXILIARY|""" +
            """(?:is|are)(?: now)? off(?! (?:sick|ill|work|duty|today|on|for|until))|salta(?:no)?|slitta(?:no)?|""" +
            """(?:has|have) had to (?:cancel|postpone)|(?:a|ont) dû (?:annuler|reporter)|""" +
            // "The clinic has to cancel Thursday", where the reader is not the one who must.
            """(?<!you )(?:has|have) to (?:cancel|postpone|reschedule)(?= (?:your|our|$NAMED_DAY))|""" +
            """(?:ha|hanno) dovuto (?:annullare|rinviare)|""" +
            """fällt|fallen|findet|finden|$MUST_FALL_OUT|""" +
            """wird(?: \p{L}{1,14}){0,4}? nichts)(?![\p{L}])""",
    )

/** "Confirmed and can be cancelled online": what may be done to the visit, and is not. */
private val MAY_BE_DONE =
    foldedRegex(
        """(?<![\p{L}])(?:can(?: (?!not )\p{L}{1,12}){0,2}? be $PARTICIPLE(?: (?:or|and) $PARTICIPLE)?|""" +
            """(?:kann|können)(?:(?! nicht )(?: \p{L}{1,14})){0,4}? $PARTICIPLE werden|""" +
            """(?:peut|peuvent)(?: (?!pas |plus )\p{L}{1,12}){0,2}? être $PARTICIPLE|""" +
            """(?:può|possono)(?: \p{L}{1,12}){0,2}? (?:essere )?$PARTICIPLE)(?![\p{L}])""",
    )

/** A bill, a payment or an order that is off takes no visit with it. */
private fun callsOffWhatIsOwed(sentence: String): Boolean =
    AS_ONE_CLAUSE
        .replace(sentence, " ")
        .split(',', ';', ':')
        .any { CALLING.containsMatchIn(it) && isOwed(it) && !A_THING_OFF.containsMatchIn(it) }

private fun isOwed(clause: String): Boolean = OWED_MONEY.containsMatchIn(clause) || ORDER_WORDS.containsMatchIn(clause)

/** "L'ancienne facture, elle, a été annulée" is one clause. */
private val AS_ONE_CLAUSE = Regex(""", (?:elle|lui|il),""")

internal val OWED_MONEY =
    foldedRegex(
        """(?<![\p{L}])(?:$BILL_NOUN|payment|\p{L}{0,12}zahlung|paiement|pagamento|refund|erstattung|""" +
            """remboursement|rimborso)(?![\p{L}])""",
    )

/** "Aus unserem Ausflug wird nichts" calls off, for all its "nichts". */
private val FALLS_THROUGH = Regex("""(?<![\p{L}])wird(?: \p{L}{1,14}){0,4}? nichts""")

private val NOT_AT_ALL =
    foldedRegex(
        """(?<![\p{L}])(?:nothing|never|nie(?:mals)?|jamais|nichts(?! wird)|rien|niente|nulla|no need|""" +
            """keine? sorge|kein grund|""" +
            """pas besoin|inutile d|non serve)(?![\p{L}])""",
    )

/** What the reader may do, or how it is done. */
internal val AN_OFFER =
    foldedRegex(
        """(?<![\p{L}])(?:you (?:can|may)|sie können|du kannst|ihr könnt|vous pouvez|tu peux|puoi|potete|""" +
            """si può|how to|comment (?:annuler|reporter)|come (?:annullare|disdire))(?![\p{L}])""",
    )

/** Somebody else who calls theirs off: "another patient has cancelled". */
private val ANOTHERS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:my other|mes autres|meine[nr]? anderen|i miei altri|gli altri)|""" +
            """(?:another|other|ein(?:e)? andere[rns]?|un(?:e)? autre|un(?:'| )altr[oa])""" +
            """(?: \p{L}{1,14})? (?:patient|client|customer|kunde|kundin|patientin|cliente|paziente|person|""" +
            """family|couple)|(?:mr|mrs|ms|dr|herrn?|frau)\.? \p{L}{1,20}'s|""" +
            """(?:quell[oa] (?:del|della|di)|cel(?:le|ui) (?:du|des|de la))|""" +
            """team meeting|staff meeting|teambesprechung|réunion d'équipe|riunione di (?:squadra|team))""" +
            """(?![\p{L}])""",
    )
