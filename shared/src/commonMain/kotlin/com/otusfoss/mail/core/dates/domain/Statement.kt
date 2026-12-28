package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsBefore

/*
 * The one check for every sentence that hides a date or takes one back: paid, called off, a plan
 * that ended, nothing owed. Such a sentence has to state its fact. A question, a wish, a condition,
 * a rule for anyone and a part of the whole state nothing, so the bill or the booking stays. Each
 * reaches as far as its grammar does: a condition over what follows it, a wish over its clause.
 */

/** Whether this folded sentence states the fact at [fact] about this bill or this booking. */
internal fun String.states(fact: IntRange): Boolean {
    if (endsWith('?') || A_PART.containsMatchIn(this)) return false
    val from = minOf(fact.first, length)
    val to = minOf(fact.last + 1, length)
    val reach = substring(startOfPart(from, HARD_BREAK), from)
    val lead = substring(startOfPart(from, SOFT_BREAK), from)
    val tail = substring(to, SOFT_BREAK.find(this, to)?.range?.first ?: length)
    val clause = lead + substring(from, to) + tail
    return !asksByItsOrder(reach + substring(from, to)) &&
        !CONDITION.containsMatchIn(reach) &&
        !CONDITION.containsMatchIn(tail) &&
        !hangsOnWhatFollows(to + tail.length) &&
        !dependsOrIsWished(fact) &&
        !TO_COME.matchesAt(this, to) &&
        !speaksOfAnyone(clause, lead)
}

/** "Cancelled, if you do not pay": a condition after the comma that closes the sentence. */
private fun String.hangsOnWhatFollows(comma: Int): Boolean {
    if (getOrNull(comma) != ',') return false
    val after = substring(comma + 1).trimStart()
    return CONDITION.matchesAt(after, 0) && ',' !in after && !ASKS_THE_READER.containsMatchIn(after)
}

/** "Cancelled, if you have questions call us": the condition belongs to the request. */
private val ASKS_THE_READER =
    wholeWords(
        listOf("please", "call", "contact", "let us know", "get in touch", "ignore", "disregard", "bitte") +
            listOf("melden", "rufen", "kontaktieren", "ignorieren", "veuillez", "merci de", "contactez", "appelez") +
            listOf("ignorez", "si prega", "contattateci", "chiamateci", "ignorare"),
    )

/** Whether any match of [pattern] in this folded sentence is stated. */
internal fun String.statesAny(pattern: Regex): Boolean = pattern.findAll(this).any { states(it.range) }

/** As [statesAny], where the words between a thing and what happened to it may hold a "not". */
internal fun String.affirms(pattern: Regex): Boolean =
    pattern.findAll(this).any { !negates(it.range) && states(it.range) }

/** Whether this folded sentence only supposes what it says: "if", "when", "once you". */
internal fun String.isSupposed(): Boolean = CONDITION.containsMatchIn(this)

/** Whether a negation stands right before [fact] or inside it: "not paid", "nicht bezahlt". */
internal fun String.negates(fact: IntRange): Boolean =
    NEGATION.containsMatchIn(
        wordsBefore(fact.first, NEGATION_REACH) + substring(fact.first, minOf(fact.last + 1, length)),
    )

/** Where the part of this sentence that holds [place] starts, the parts being split by [marks]. */
private fun String.startOfPart(
    place: Int,
    marks: Regex,
): Int =
    marks
        .findAll(substring(0, place))
        .lastOrNull()
        ?.let { it.range.last + 1 } ?: 0

/** "Was your flight cancelled" and "Wurde Rechnung 88213 bezahlt" ask without a question mark. */
private fun asksByItsOrder(part: String): Boolean {
    val opening = part.trimStart()
    return VERB_FIRST.containsMatchIn(opening) || TURNED_ROUND.containsMatchIn(opening)
}

/** Whether what leads to [fact] makes it wished, asked, still to come or denied. */
internal fun String.dependsOrIsWished(fact: IntRange): Boolean {
    val from = minOf(fact.first, length)
    val said = ANNOUNCING.replace(substring(startOfPart(from, SOFT_BREAK), from), " ")
    val own = substring(from, minOf(fact.last + 1, length))
    // The fact's own words tell "we will have to cancel" from "we will cancel".
    val inability = NEGATION.containsMatchIn(own)
    return WISHED.findAll(said + own).any { it.range.first < said.length && !(inability && CAN.matches(it.value)) } ||
        NOT_YET_THERE.findAll(said + own).any { it.range.first < said.length } ||
        NEGATION.containsMatchIn(said.wordsBefore(said.length, NEGATION_REACH))
}

/**
 * "Whose flight" is anyone's. "A booking is cancelled" and "all cancelled bookings" are too, but
 * "all classes have been cancelled" may well be the reader's.
 */
private fun speaksOfAnyone(
    clause: String,
    lead: String,
): Boolean =
    ANYONE.containsMatchIn(clause) ||
        (
            !HAPPENED.containsMatchIn(clause) &&
                !OF_ONE_DAY.containsMatchIn(clause.withDaysSpoken()) &&
                (
                    EVERY_ONE.containsMatchIn(clause) || ONE_OF_ANY.containsMatchIn(lead) ||
                        SOME_OF_ALL.containsMatchIn(lead)
                )
        )

private const val NEGATION_REACH = 30

/** What starts a new thought, which a condition before it does not reach. */
private val HARD_BREAK = Regex("""[.!?;:](?= )| - |[()]| (?:but|aber|mais|however|jedoch) """)

/** What parts two clauses of one thought. A comma between digits is a price's. */
private val SOFT_BREAK = Regex(HARD_BREAK.pattern + """|,(?!\d)| (?:and|und|et|ed|sowie) """)

private val CONDITION =
    Regex(
        wholeWords(
            listOf("if", "unless", "in case", "in the event", "were to", "whether") +
                listOf("provided (?:that|your|the|you)", "when", "where", "whenever", "wherever", "once") +
                listOf("as soon as", "falls", "sofern", "sollten?", "wenn", "im falle?", "für den fall") +
                listOf("ob", "sobald", "wann immer", "solange", "dans le cas où", "au cas où", "en cas de") +
                listOf("bei (?:verspätung|nichterscheinen|verhinderung)") +
                listOf("lorsqu\\p{L}{0,3}", "quand", "dès qu\\p{L}{0,3}", "une fois") +
                // "Außer eine Vorstellung fällt aus": what follows is the exception, and no news.
                listOf("außer (?:wenn|falls|bei|eine)", "es sei denn", "sauf si", "sauf s'il", "salvo che") +
                listOf("nel caso", "in caso di", "qualora", "quando", "appena", "non appena") +
                // A rule for being late or giving notice.
                listOf("less than", "after \\d{1,3} (?:minutes|mins|hours|days)", "nach \\d{1,3} (?:minuten|stunden)") +
                listOf("\\d{1,3} (?:hours'?|stunden) (?:notice|before|vorher|im voraus)"),
        ).pattern +
            // "Should the show be cancelled", and not "you should get a refund".
            """|(?:^|[,;] )should (?:you|your|the|this|there|it|any) |^were (?:your|the|this) |""" +
            // French "si" and Italian "se" are also other words, so only what follows tells.
            """(?<![\p{L}])(?:si (?:vous|votre|vos|tu|ton|ta|le|la|les|l'|un|une|des|nous|notre|ce|cette|ces|""" +
            """je|mon|ma|elle)|s'ils?(?! (?:vous|te) plait)|se (?:il|lo|la|i|gli|le|l'|un|uno|una|non|per|hai|ha|""" +
            """avete|vuoi|vuole|volete|dovesse|dovessi|doveste|viene|venisse|e|fosse|il tuo|il suo|questo|""" +
            """questa|tu|lei))(?![\p{L}])""" +
            """|(?<![\p{L}])(?:si l'|se l'|s'il )""" +
            // "Cancel before Friday and your plan will not renew."
            """|(?:^|[.,;] )cancel(?: your \p{L}{1,20})? (?:before|by) """,
    )

/** Words that make what follows asked for, wished, allowed or to come. */
private val WISHED =
    Regex(
        wholeWords(
            listOf("please", "kindly", "pls", "ensure", "make sure", "check (?:that|whether)", "verify") +
                listOf("i hope", "we hope", "ich hoffe", "wir hoffen", "j'espère", "nous espérons", "spero") +
                listOf("speriamo") +
                listOf("can", "could", "might", "would", "should", "shall", "must", "need(?:s)? to be") +
                listOf("will(?! (?:need|have) to)", "to be", "to get", "going to") +
                listOf("bitte", "stellen sie (?:bitte )?sicher", "sicherstellen", "achten sie", "kann", "können") +
                listOf("könnte\\p{L}?", "muss", "müssen(?! wir)", "soll\\p{L}{0,2}", "dürfen", "möchte\\p{L}?") +
                listOf("veuillez", "merci de", "prière de", "assur(?:er|ez)", "vérifi(?:er|ez)", "peut", "peuvent") +
                listOf("pouvez", "peux", "pourra\\p{L}{0,3}", "devez", "doit", "doivent", "devra\\p{L}{0,2}") +
                listOf("si prega", "la preghiamo", "assicur\\p{L}{0,6}", "controll\\p{L}{0,4}", "verific\\p{L}{0,4}") +
                listOf("può", "puoi", "possono", "potete", "deve", "devi", "devono", "dovr\\p{L}{1,4}"),
        ).pattern +
            """|(?<![\p{L}])(?<!\d\.)$MAY_VERB(?![\p{L}])""" +
            """|'ll(?! (?:need|have) to)(?![\p{L}])|^(?:confirm|check)(?![\p{L}])""",
    )

/** Before a negation these say that something is not possible: "we cannot see you". */
private val CAN =
    foldedRegex(
        """(?:can|could|kann|können|könnte\p{L}?|peux|peut|pouvons|pourr(?:a|ont|ons)|posso|possiamo|potremo)""",
    )

/** "Until it is paid", "bis die Rechnung bezahlt ist": the fact is not there yet. */
private val NOT_YET_THERE =
    wholeWords(
        listOf("until", "till", "before", "after", "bis", "bevor", "ehe", "nachdem") +
            listOf("jusqu\\p{L}{0,4}", "avant(?: que)?", "après", "finché", "fino a", "prima (?:di|che)", "dopo"),
    )

/** What only frames the news: "we are writing to let you know", "bitte beachten Sie". */
private val ANNOUNCING =
    wholeWords(
        listOf("please (?:note|be advised|be aware|find(?: attached| enclosed)?)", "kindly note") +
            listOf("(?:would like|wish|want|wanted|writing|write) to (?:inform|let|tell|confirm|advise|notify)") +
            listOf("(?:can|may|am pleased to|are pleased to) (?:now )?(?:confirm|inform)", "bitte beachten sie") +
            listOf("wir (?:möchten|dürfen) (?:sie|dich|ihnen|dir)", "(?:hiermit )?können wir(?: ihnen)? bestätigen") +
            listOf("veuillez noter", "merci de noter", "(?:nous )?(?:souhaitons|tenons à) vous") +
            listOf("si prega di notare", "desideriamo (?:informar|comunicar)\\p{L}{0,3}"),
    )

/** "Receipt to follow", "Quittung folgt": what is named is still to come. */
private val TO_COME =
    Regex("""[ ,]{0,2}(?:will )?(?:to follow|follows|folgt|folgen|suivra|suivront|seguira|seguiranno)(?![\p{L}])""")

/** Another's booking, never this one. */
private val ANYONE =
    wholeWords(
        listOf("whose", "for events that", "for events which", "passengers", "customers", "guests", "anyone") +
            listOf(
                "those (?:who|that)",
                "(?:flights|tickets|bookings|events|orders|reservations|appointments|classes) (?:that|which)",
            ) +
            listOf("(?:a|an|any) (?:booking|reservation|appointment|order|ticket|visit) (?:that|which)", "one that") +
            listOf("(?:every|each) (?:booking|reservation|appointment|order|ticket|visit|class) (?:that|which)") +
            listOf("deren", "dessen") +
            listOf("fluggäste", "passagiere", "kunden", "eine (?:buchung|reservierung|bestellung), (?:die|welche)") +
            listOf("ein (?:termin|ticket), (?:der|das|welche[rs])", "dont (?:le|la|les|l'|un|une)", "passagers") +
            listOf("(?:une réservation|une commande) qui", "(?:il|la|i|le) cui", "chi (?:ha|è)") +
            listOf("passeggeri", "clienti", "(?:una prenotazione|un appuntamento|un ordine|un biglietto) che"),
    )

/** Words for every one, which a rule speaks in. "All'" is Italian for "at the", and "alle 9" a clock. */
private val EVERY_ONE =
    Regex(
        wholeWords(
            listOf("every", "each", "jede[rsmn]?", "toute?s?(?: les| la| le)?", "tous les", "chaque", "ogni") +
                listOf("qualsiasi"),
        ).pattern +
            // "You are all settled" is every part of the reader's, not everyone's.
            """|(?<![\p{L}])(?:any(?! of (?:your|our)| (?:more|longer))|""" +
            """(?<!after )all(?!'| (?:of )?(?:your|our)| (?:settled|paid|sorted|done|set|up to date)(?![\p{L}]))|""" +
            """alle(?! \d| ore| ihre| deine))(?![\p{L}])""",
    )

/** "All lessons on 3 March" are those of one day, and no rule. */
private val OF_ONE_DAY =
    foldedRegex(
        """(?<![\p{L}])(?:all|alle|tous les|toutes les|tutti (?:gli|i)|tutte le) (?:[\p{L}'-]{1,20} ){1,2}""" +
            """(?:on|am|vom|du|del|dell[ae]) (?:today|tomorrow)(?![\p{L}])""",
    )

private val HAPPENED =
    wholeWords(
        listOf("was", "were", "has", "have", "had", "got", "wurde", "wurden", "hat", "haben") +
            listOf("(?:a|ont)(?: \\p{L}{1,20})? été", "avons", "abbiamo", "stat[oaie]") +
            listOf("wir müssen", "müssen wir", "nous devons", "dobbiamo", "$NAMED_DAY(?:'s)?"),
    )

private val ONE_OF_ANY =
    Regex(
        """(?<![\p{L}])(?:a|an|ein|eine|einen|un|une|uno|una) (?:[\p{L}-]{1,20} )?""" +
            """(?:booking|reservation|appointment|ticket|order|table|event|show|class|session|termin|buchung|""" +
            """reservierung|bestellung|rendez-vous|commande|prenotazione|appuntamento|ordine)(?![\p{L}])""",
    )

/** "Unpaid bookings are cancelled": a plural that opens the clause with no "your" before it. */
private val SOME_OF_ALL =
    Regex(
        """^ ?(?:(?!your |the |our |these |ihre |die |deine |vos |les |nos )\p{L}{1,20} )?""" +
            """(?:bookings|reservations|appointments|tickets|orders|shows|events|classes|termine|buchungen|""" +
            """reservierungen|bestellungen|commandes|prenotazioni|appuntamenti)(?![\p{L}])""",
    )

private const val SETTLED_PART = "(?:paid|settled|bezahlt|beglichen|payée?|réglée?|pagat[oa]|saldat[oa])"

/** A part of the whole leaves the rest standing: "partly paid", "£50.00 is missing". */
internal val A_PART =
    wholeWords(
        listOf("partly", "partially", "in part", "teilweise", "zum teil", "en partie", "partiellement") +
            listOf("parzialmente", "in parte", "(?:is|are|still) missing", "fehl(?:t|en) noch", "il manque") +
            listOf("manc(?:a|ano) ancora", "part[ -]paid", "(?<!\\d)\\d{1,2} ?% $SETTLED_PART"),
    )

/** "Has invoice 88213 been paid", "Ist Ihr Flug annulliert": the verb opens the question. */
private val VERB_FIRST =
    foldedRegex(
        """^(?:(?:has|have|had|was|were|is|are|did|does|do|can|could|will|would|should) """ +
            """(?:you|your|the|this|that|it|we|my|our|there|invoice|bill|payment)|may (?:you|i|we|it|the|this)|""" +
            """(?:wurde|wurden|ist|sind|hat|haben|hast|war|waren|wird|werden|kann|können|könnte) """ +
            """(?:die|der|das|ihre?[mnrs]?|deine?[mnrs]?|unsere?|wir|sie|du|er|es|diese[rs]?|eine?|""" +
            """\p{L}{0,20}rechnung))(?![\p{L}])""",
    )

private val TURNED_ROUND = Regex("""^(?:est-ce|avez-vous|as-tu)(?![\p{L}])|-t-(?:il|elle|on)(?![\p{L}])""")

/** "No. 42" and "no 42" are numbers. */
private val NEGATION =
    Regex(
        """(?<![\p{L}])(?:no(?!\.| ?[a-z]{0,3}\d)|not|never|cannot|kein\p{L}{0,2}|nicht|nie|pas|aucune?|jamais|""" +
            """non(?!-)|nessun[oa]?)(?![\p{L}])|n't""",
    )
