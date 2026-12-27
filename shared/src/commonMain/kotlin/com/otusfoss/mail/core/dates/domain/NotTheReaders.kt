package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords
import com.otusfoss.mail.core.text.wordsAfter
import com.otusfoss.mail.core.text.wordsBefore

/**
 * Whether the due phrase at [cue] speaks of nothing its reader has to do by then: a day that is past
 * already, a birth, a contest, goods of an order to send back, or work someone else takes on.
 */
internal fun DateLine.isNotTheReaders(
    cue: Cue,
    sentence: String,
    context: SourceContext,
): Boolean {
    val said = folded.substring(cue.range)
    val led = folded.wordsBefore(cue.range.first, LEAD) + said
    return WAS_DUE.containsMatchIn(led) ||
        (context.words.pregnancy && said.startsWith("due")) ||
        (said == "einsendeschluss" && !HANDED_IN.containsMatchIn(sentence)) ||
        (context.words.order && SENT_BACK.containsMatchIn(sentence)) ||
        takenOn(cue, context) ||
        isByAnother(sentence) ||
        SENDERS_OWN.containsMatchIn(sentence) ||
        isAnothersRent(cue) ||
        asksForNothingOwed("${context.subjectOfNoBill()} $sentence", "$folded ${context.below}") ||
        (context.words.deposit && said.isAMaturity())
}

/** Whether [sentence] names who hands in or pays, and it is not the reader. */
private fun isByAnother(sentence: String): Boolean =
    HANDED_IN_BY_ANOTHER.containsMatchIn(sentence) || PAID_BY_ANOTHER.containsMatchIn(sentence)

/** "Must be paid by the landlord by": somebody who is not the reader pays it. */
private val PAID_BY_ANOTHER =
    foldedRegex(
        """(?<![\p{L}])(?:be (?:paid|settled) by (?:the|your) (?:landlord|landlady|insurer|employer) """ +
            """(?:by|before|on or before|no later than)|""" +
            """(?:muss|wird) (?:vom|von (?:ihrem|deinem)) (?:vermieter|versicherer|arbeitgeber) """ +
            """$SAME_SENTENCE{0,60}?(?:bezahlt|beglichen) werden|""" +
            """(?:être|sera) (?:réglée?|payée?) par (?:le |l'|votre )(?:propriétaire|bailleur|assureur|employeur))""" +
            """(?![\p{L}])""",
    )

/** "Sarah's rent", "le loyer de Julien": somebody else pays it, unless the reader is asked to. */
private fun DateLine.isAnothersRent(cue: Cue): Boolean {
    val around = sentence(cue.range)
    val written = text.substring(around)
    val asked = NEWS_ONLY.replace(written) { " ".repeat(it.value.length) }
    return ANOTHERS_RENT.findAll(written).any { !namesAMonth(it.value) } &&
        !speaksToTheReader(asked.folded(), asked) &&
        !ASKED_TO_PAY_IT.containsMatchIn(asked.folded())
}

/** "February's rent" and "die Miete von Februar" say which rent, not whose. */
private fun namesAMonth(words: String): Boolean =
    words.folded().split(' ', '\'').any { isMonth(it) || isMonth(it.removeSuffix("s")) }

/** The subject of a bill names what was billed, a building survey or a tooth extraction. */
private fun SourceContext.subjectOfNoBill(): String = subject.takeUnless(BILL_SUBJECT::containsMatchIn).orEmpty()

/** "J'ai une facture à payer": the sender's own bill. */
private val SENDERS_OWN =
    foldedRegex(
        """(?<![\p{L}])(?:i have|i've got|j'ai|ho|ich habe) (?:a|an|une|una|eine) """ +
            """\p{L}{0,20}(?:bill|invoice|facture|fattura|bolletta|rechnung),? """ +
            """(?:to pay|à payer|à régler|da pagare|zahlbar|zu (?:be)?zahlen)(?![\p{L}])""",
    )

/** "Just so you know", "comme tu sais": words to the reader that only bring news. */
private val NEWS_ONLY =
    Regex(
        """(?<![\p{L}])(?:(?:just )?(?:so|as) (?:that )?you (?:may )?know|you know|(?:to )?let(?:ting)? you know|""" +
            """i(?:'ll| will) (?:let you know|tell you|keep you posted)|for your information|""" +
            """wie (?:du|ihr|Sie) (?:ja )?(?:wei(?:ss|ß)t|wisst|wissen)|damit (?:du|ihr|Sie) (?:es |das )?""" +
            """(?:bescheid )?(?:wei(?:ss|ß)t|wisst|wissen)|zu (?:deiner|eurer|Ihrer) (?:info|information)|""" +
            """ich (?:sage|gebe) (?:dir|euch|Ihnen) (?:dann )?bescheid|comme (?:tu sais|vous savez)|""" +
            """pour (?:ta|ton|votre) info(?:rmation)?|je (?:te|vous) (?:tiens|tiendrai) au courant|""" +
            """je (?:te|vous) (?:dirai|pr[ée]viendrai)|come (?:sai|sapete)|per (?:tua|vostra|sua) informazione|""" +
            """(?:ti|vi) (?:faccio|far[oò]) sapere|(?:ti|vi) (?:tengo|terr[oò]) aggiornat[oaie])(?![\p{L}])""",
        RegexOption.IGNORE_CASE,
    )

/** "Bitte überweise du sie": a request that the reader pays, without a word for "you". */
private val ASKED_TO_PAY_IT =
    foldedRegex(
        """(?<![\p{L}])(?:(?:please|bitte) """ +
            """(?:pay|send|transfer|überweis\p{L}{0,2}|bezahl\p{L}{0,2}|zahl\p{L}{0,2})|""" +
            """(?:überweis|bezahl|zahl|übernimm)\p{L}{0,2} du|merci de (?:payer|régler|verser))(?![\p{L}])""",
    )

private val ANOTHERS_RENT =
    Regex(
        """(?<![\p{L}])(?:(?!(?:Today|Here|That|It|St)')\p{Lu}\p{Ll}{1,20}'s rent|[Ll]oyer de \p{Lu}\p{Ll}{1,20}|""" +
            """(?!(?:Ihre|Deine|Eure|Unsere|Diese|Jede)s? )\p{Lu}\p{Ll}{1,20}s Miete|""" +
            """[Mm]iete von \p{Lu}\p{Ll}{1,20}|[Aa]ffitto di \p{Lu}\p{Ll}{1,20})(?![\p{L}])""",
    )

/** Whether the sentence, the rest of its line or the line under it says who sees to it. */
private fun DateLine.takenOn(
    cue: Cue,
    context: SourceContext,
): Boolean {
    val from = sentence(cue.range).first
    val said = folded.substring(from, cue.range.last + 1) + folded.wordsAfter(cue.range.last + 1, LOOK)
    val rest = "$said ${context.below}"
    return SEEN_TO.containsMatchIn(rest) || NAMED_PAYS.containsMatchIn(text.substring(from))
}

/**
 * A survey, a contest, a gift to make, a vote, a paper to offer, or a reminder somebody else got. A
 * questionnaire is a form when [around] says what cannot be done without it, or asks to have it back
 * and seeks no opinion.
 */
private fun asksForNothingOwed(
    words: String,
    around: String,
): Boolean {
    val form =
        NEEDED_WITHOUT.containsMatchIn(around) ||
            (HANDED_BACK.containsMatchIn(around) && !OPINION.containsMatchIn("$words $around"))
    val asked = if (form) QUESTIONNAIRE.replace(words, " ") else words
    return NOTHING_OWED.containsMatchIn(asked) || SOMEBODY_ELSES.containsMatchIn(asked)
}

private val QUESTIONNAIRE = wholeWords(listOf("fragebogen", "questionnaire", "questionario"))

private val HANDED_BACK =
    foldedRegex(
        """(?<![\p{L}])(?:abgeben|zurückgeben|hand (?:it|them) in|hand in|""" +
            """geben sie (?:ihn|es)$SAME_SENTENCE{0,60}?(?<![\p{L}])ab|""" +
            """(?:à|de) (?:nous )?(?:rendre|remettre)|rendez-le|remettez-le|riconsegn\p{L}{0,6}|""" +
            """(?:senden|schicken) sie (?:ihn|es|den|das|uns)$SAME_SENTENCE{0,80}?(?<![\p{L}])zurück|""" +
            """(?:va|deve essere) (?:consegnat|restituit)[oa])(?![\p{L}])""",
    )

/** What only a survey asks for or promises. */
private val OPINION =
    foldedRegex(
        """(?<![\p{L}])(?:feedback|opinion\p{L}{0,2}|meinung|zufrieden\p{L}{0,4}|avis|satisfaction|gradimento|""" +
            """research|recherche|ricerca|forschung|improve|besser|améliorer|migliorare|win|gagner|vinc\p{L}{1,4}|""" +
            """gefallen|gefällt|bewert\p{L}{0,6}|\p{L}{0,12}zufriedenheit|""" +
            """prize|premio|befragung)(?![\p{L}])""",
    )

/** "Without your details we cannot process the invoice." */
private val NEEDED_WITHOUT =
    foldedRegex(
        """(?<![\p{L}])(?:ohne|without|sans|senza) [^.!?]{0,60}?(?<![\p{L}])""" +
            """(?:können wir|we (?:can ?not|can't|are unable)|nous ne|non (?:possiamo|potremo))(?![\p{L}])""",
    )

private val NOTHING_OWED =
    wholeWords(
        listOf(
            "surveys?",
            "questionnaire",
            "\\p{L}{0,14}umfrage",
            "fragebogen",
            "sondage",
            "enquête",
            "sondaggio",
            "questionario",
        ) +
            listOf("contest", "competition", "raffle", "prize draw", "wettbewerb", "gewinnspiel", "verlosung") +
            listOf("concours", "tirage au sort", "concorso", "estrazione", "gewinnen sie", "und gewinnen", "gagnez") +
            listOf("e vinci", "e vincete", "per vincere", "geschenkt", "donations?", "donate", "spenden?") +
            listOf("faire un don", "votre don", "donazione", "proxy", "cast your vote", "your vote", "abstract") +
            listOf("call for (?:papers|proposals)", "appel à contributions"),
    )

/** A copy of what was sent to another, or a task that another was given. */
private val SOMEBODY_ELSES =
    Regex(
        """(?<![\p{L}])(?:(?:we(?:'ve| have)? reminded|copy of (?:the |a )?reminder (?:we )?sent to|""" +
            """(?<!you )(?:was|has been) assigned to(?! you)|wir haben \p{L}{2,20}(?: \p{L}{2,20})? """ +
            """(?:daran )?erinnert|nous avons rappele a|abbiamo ricordato a))(?![\p{L}])""",
    )

/** A day that "falls due", which money lent to a bank does too. */
private fun String.isAMaturity(): Boolean = MATURITY.containsMatchIn(this)

private val MATURITY = foldedRegex("^fällig|^scadenza|echeance$")

private const val LOOK = 200
private const val LEAD = 16

private val WAS_DUE =
    wholeWords(
        listOf("was due", "were due", "war(?:en)? fällig", "était due?", "scadeva", "was payable") +
            listOf("était à (?:régler|payer)", "era da (?:pagare|saldare)"),
    )
private val HANDED_IN =
    wholeWords(listOf("formular", "unterlagen", "antrag", "arbeit(?:en)?", "aufgaben?", "gesuch", "anmeldung"))

/** A tax return is no parcel. */
private val SENT_BACK =
    foldedRegex(
        """(?<![\p{L}])(?<!tax )(?:return|send (?:it |them )?back|zurücksend\p{L}{0,3}|zurückschick\p{L}{0,3}|""" +
            """retourner|renvoyer|restituire|rendere)(?![\p{L}])""",
    )

/** "Our accountant is on it." */
private val SEEN_TO =
    foldedRegex(
        """(?<![\p{L}])(?:(?:our|unsere?|notre|il nostro|la nostra) \p{L}{2,20} (?:is on it|is handling|""" +
            """will take care|takes care|will handle|handles|kümmert sich|übernimmt|s'en occupe|se ne occupa))""" +
            """(?![\p{L}])""",
    )

/** "…, Dora pays it", read in the text as written for the name. */
private val NAMED_PAYS =
    Regex(""", \p{Lu}\p{L}{1,20} (?:pays|will pay|takes care|will take care|handles it|is on it)(?![\p{L}])""")
