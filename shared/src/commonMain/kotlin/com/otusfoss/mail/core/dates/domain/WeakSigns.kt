package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex

/*
 * "The hygienist is off sick. We'll contact you as soon as we have another slot" takes a visit back
 * with no word for it. One such sign alone says little, and two together tell what a reader would
 * understand. Only a later mail of a conversation asks here.
 */

private enum class Sign(
    /** One of these stands in every text that holds the sign. Looking for them is far cheaper. */
    private val stems: List<String>,
    private vararg val words: Regex,
    /** Whether the sign is of the visit itself. The others only go with such a one. */
    val ofTheVisit: Boolean = true,
    /** A word that turns the sign into its opposite. */
    private val saysNot: Regex? = null,
) {
    Sorry(
        listOf("sorry", "afraid", "unfortun", "regret", "apolog", "leid", "bedau", "malheureu") +
            listOf("desole", "navre", "regrett", "purtroppo", "spiacent", "dispiace"),
        sign(
            """(?:sorry(?! (?:i missed|to (?:hear|bother|chase)|for (?:the |my |our )?(?:late|delay|slow|confusion|""" +
                """reminder))(?![\p{L}]))|afraid|unfortunately|regret|apologi[sz]e|apologies|leider|bedauern?|""" +
                """malheureusement|désolée?s?|navrée?s?|regrettons|regrette|purtroppo|spiacent[ei]|dispiace)""",
        ),
        sign("""tut (?:mir|uns) (?:\p{L}{1,10} ){0,2}?leid"""),
        ofTheVisit = false,
    ),
    NobodyThere(
        listOf("sick", " ill", "unwell", "poorly", "flu", "covid", "hospital", "cover", "staffed") +
            listOf("broken", "krank", "verletzt", "verhindert", "fieber", "grippe", "spital", "besetzt") +
            listOf("personal", "malad", "souffrant", "absent", "bless", "arret", "remplac", "malat") +
            listOf("influenz", "assente", "ospedale", "temperature", "fever", "fievre", "creve", "febbre"),
        sign("""(?:is|are|am|i'm|has|been|fallen|gone|called in|off)(?: \p{L}{1,12})? (?:sick|ill|unwell|poorly)"""),
        sign("""sick leave|(?:has|have|got|with)(?: \p{L}{1,8})? (?:flu|covid)|in hospital"""),
        sign("""(?:no|without) cover|short[ -]staffed|nicht besetzt|unterbesetzt|personalmangel|sans remplaçante?"""),
        sign("""(?:has|have) broken (?:her|his|my|their)"""),
        sign("""(?:ist|bin|sind|liege|liegt)(?: \p{L}{1,12}){0,3}? (?:krank|erkrankt|verletzt|verhindert)"""),
        sign("""erkrankt|krankgeschrieben|krankheits(?:fall|bedingt)|mit (?:fieber|grippe)"""),
        sign("""im (?:spital|krankenhaus)|(?:have|got|running|with) a (?:temperature|fever)|habe fieber"""),
        sign("""(?:de la|\d\d(?:[.,]\d)? de|avec de la) fièvre|crève|(?:ho|con) la febbre|\d\d(?:[.,]\d)? di febbre"""),
        sign("""(?:est|suis|sont)(?: \p{L}{1,14})? (?:malade|souffrante?|absente?|blessée?)"""),
        sign("""arrêt maladie|hospitalisée?"""),
        sign("""(?:è|sono)(?: \p{L}{1,14})? (?:malat[oa]|influenzat[oa]|assente)|in malattia|in ospedale"""),
    ),
    Broken(
        listOf("broken", "packed up", "flood", "burst", "power cut", "out of order", "failed", "defekt") +
            listOf("kaputt", "wasser", "strom", "uberschw", "ausser b", "panne", "degat", "inond") +
            listOf("coupure", "guast", "rott", "allagat", "fuori s"),
        sign("""(?:broken(?: down)?|packed up|flooded|burst|power cut|out of order|has failed)"""),
        sign("""defekt|kaputt|wasserschaden|stromausfall|überschwemmt|ausser betrieb"""),
        sign("""en panne|dégât des eaux|inondée?|coupure de courant|guast[oa]|rott[oa]|allagat[oa]|fuori servizio"""),
        ofTheVisit = false,
    ),
    Refund(
        listOf("refund", "money back", "reimburs", "erstatt", "geld", "rembours", "rimbors"),
        sign("""refund(?:ed)?|money back|reimbursed?"""),
        sign("""\p{L}{0,4}erstatte[nt]|geld\p{L}{0,8} (?:\p{L}{1,10} ){0,3}?zurück"""),
        sign("""rembours\p{L}{1,6}|rimbors\p{L}{1,7}"""),
        // "We can't refund the booking fee" returns nothing.
        saysNot = sign(NO),
    ),
    NoToTheDay(
        listOf(" no ", "no ", "not ", "n't", "cannot", "nicht", "kein", "pas", "plus", "non ") +
            listOf("impossible", "niente", "fichu", "tombe a", "raus"),
        sign("""$NAMED_DAY(?: [\p{L}']{1,12},?){0,4}? (?:$NO|fichu|tombe à l'eau|raus)"""),
        sign("""$NO(?: [\p{L}']{1,12}){0,4}? $NAMED_DAY"""),
    ),
    AnotherDay(
        listOf("?", "other", "new ", "different", "alternative", "available", "after", "following") +
            listOf("next", "when ", "neue", "andere", "wieder", "nachste", "ersatz", "spater", "wann ") +
            listOf("sonst ", "autre", "nouve", "prochain", "suivante", "d'apres", "altr", "nuov", "prossim") +
            listOf("settimana"),
        sign("""(?:another|new|different|alternative|next available|other) (?:date|day|time|slot|appointment|week)"""),
        // "Friday?", "Shall we look at the first week of February?", and not "Can you send it by Friday?"
        foldedRegex(
            """(?:^|[.!?\n]) ?(?:(?!(?:by|before|until|till|bis|vor|avant|entro|prima) )[^ .!?\n]{1,14} ){0,8}?""" +
                """(?:$NAMED_DAY|$MONTH)(?! (?:i|we|you) )(?: [^ .!?\n]{1,14}){0,3} ?\?""",
        ),
        sign("""(?:week|month) after|(?:following|next) week|when (?:else|would|could)"""),
        sign("""what does your \p{L}{3,10} look like"""),
        sign("""(?:neue[nr]?|andere[nrs]?|wieder(?: einen)?|nächste[nr]?) (?:termin|tag|datum|woche)|ersatztermin"""),
        sign("""wochen? später|wann (?:würde|hätte[nt]?|passt|ginge|könnte[nt]?)|sonst passen"""),
        sign("""(?:autre|nouvelle|nouveau|prochaine) (?:date|jour|créneau|moment|rendez-vous|semaine)"""),
        sign("""semaine (?:suivante|prochaine|d'après)"""),
        sign("""(?:altr[oa]|nuov[oa]|prossim[oa]) (?:giorno|orario|settimana)"""),
        sign("""(?:un'altra|altra|nuova) data|(?:altro|nuovo) (?:appuntamento|posto)|settimana (?:dopo|prossima)"""),
    ),
    InTouch(
        listOf("will ", "'ll ", "melde", "ruf", "telefon", "contact", "rappel", "appel", "contatt") +
            listOf("chiam", "sentiamo"),
        sign("""(?:we|i|they)(?:'ll| will) (?:be in touch|contact you|get back to you|call|ring|phone|write)"""),
        sign("""melden? (?:wir uns|ich mich|uns|mich)|rufen? (?:wir |ich )?(?:sie|dich) an|telefonieren"""),
        sign("""(?:vous|te|nous) ?(?:recontact|rappel|appel)\p{L}{1,6}|on se rappelle"""),
        sign("""(?:la|ti|vi) (?:ricontatt|richiam|chiam)\p{L}{1,6}|ci sentiamo"""),
        ofTheVisit = false,
    ),
    ;

    fun mayBeIn(text: String): Boolean = stems.any { it in text }

    fun isIn(sentence: String): Boolean =
        mayBeIn(sentence) && words.any { it.containsMatchIn(sentence) } && saysNot?.containsMatchIn(sentence) != true
}

private const val NO =
    """(?:no|not|can't|cannot|won't|isn't|doesn't|nicht|nichts|kein\p{L}{0,2}|pas|plus|non|""" +
        """niente|impossible)"""

private fun sign(words: String): Regex = foldedRegex("""(?<![\p{L}])(?:$words)(?![\p{L}])""")

/** Whether the folded [sentences] of a later mail hold two signs that the visit is off. */
internal fun tellsOfTrouble(sentences: List<String>): Boolean {
    val told =
        sentences
            .map { ONCE_BETTER.replace(AS_SOON_AS.replace(it, " "), "$1 ") }
            .filterNot { it.isSupposed() || AN_OFFER.containsMatchIn(it) }
            .map { withEachDaySpoken(withoutTheWeekOfACall(it)) }
    val signs = Sign.entries.filter { sign -> told.any { it.shows(sign) } }.toSet()
    return signs.size > 1 && signs.any { it.ofTheVisit } && signs != REFUND_ON_ITS_WAY
}

/** "I'll call you next week" says when the call comes, not when the visit is. */
private fun withoutTheWeekOfACall(sentence: String): String =
    if (Sign.InTouch.isIn(sentence)) NEXT_WEEK.replace(sentence, " ") else sentence

private val NEXT_WEEK = sign("""(?:following|next) week|nächste[nr]? woche|semaine prochaine|prossima settimana""")

/** "Isn't Thursday a holiday?" says no to no day, and neither does "on Thursday not before noon". */
private fun String.shows(sign: Sign): Boolean =
    sign.isIn(this) && (sign != Sign.NoToTheDay || !(endsWith('?') || ONLY_PARTLY.containsMatchIn(this)))

/** Whether [text], folded, holds a sign, so that most mails are not read for them. */
internal fun mayTellOfTrouble(text: String): Boolean = Sign.entries.count { it.mayBeIn(text) } > 1

/** "As soon as we have another slot" is a promise, and no condition. */
private val AS_SOON_AS =
    foldedRegex("""(?<![\p{L}])(?:as soon as|once|sobald|dès qu(?:e|'\p{L}{1,4})|(?:non )?appena)(?![\p{L}])""")

/** "Je te recontacte quand je suis sur pied" promises as much, and "when your results are back" does not. */
private val ONCE_BETTER =
    foldedRegex(
        """(?<![\p{L}])((?:be in touch|contact you|get back to you|call you|ring you|""" +
            """melden? (?:wir uns|ich mich|uns|mich)|(?:vous|te) ?(?:recontact|rappel)\p{L}{1,6}|""" +
            """(?:la|ti|vi) (?:ricontatt|richiam)\p{L}{1,6}),?) """ +
            """(?:when|quand|lorsque|wenn|quando)(?=[^.!?,;]{1,30}?(?<![\p{L}])(?:better|recovered|on my feet|""" +
            """(?:i'm|i am|he's|she's) back|besser|gesund|fit|auf den beinen|sur pied|mieux|guérie?|rétablie?|""" +
            """meglio|guarit[oa]|in piedi|in forma)(?![\p{L}]))""",
    )

/** "We'll write to you about the refund" may be of anything. */
private val REFUND_ON_ITS_WAY = setOf(Sign.Refund, Sign.InTouch)
