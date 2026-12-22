package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether [sentence] asks its reader to pay or hand in, as "by" and "bis" need it to. One about
 * cancelling, one with a condition and one that says there is nothing to pay ask for nothing.
 */
internal fun asksToPay(sentence: String): Boolean {
    val words = REMINDERS.replace(sentence, " ")
    val verbs = PAYING_VERB.findAll(words).map { it.range }.toList()
    return (verbs.isNotEmpty() || SPLIT_VERB.containsMatchIn(words)) &&
        !CANCELLING.containsMatchIn(words) &&
        !CONDITION.containsMatchIn(words) &&
        verbs.none { negatedAround(words, it) }
}

/**
 * Whether [sentence] asks its reader for something, as a phrase such as "bis spätestens" needs it
 * to, since a sender's own promise is worded the same.
 */
internal fun asksReader(sentence: String): Boolean =
    PAYABLE.containsMatchIn(sentence) ||
        (PAYS.containsMatchIn(sentence) && ARRIVES.containsMatchIn(sentence)) ||
        ASKING.findAll(sentence).any { !isSendersOwn(sentence, it.range.first) }

/** Whether what stands before [place] makes the sender the one who acts: "we will reply by". */
internal fun isSendersOwn(
    text: String,
    place: Int,
): Boolean = SENDER.containsMatchIn(text.substring(maxOf(0, place - SENDER_REACH), place))

/** "You can return it by" grants something and asks for nothing. */
internal fun grantsOnly(sentence: String): Boolean = MAY.containsMatchIn(sentence) && !PAYS.containsMatchIn(sentence)

private fun negatedAround(
    sentence: String,
    verb: IntRange,
): Boolean {
    val from = maxOf(0, verb.first - BEFORE_VERB)
    val around = sentence.substring(from, minOf(sentence.length, verb.last + AFTER_VERB))
    return NEGATION.containsMatchIn(around)
}

private const val BEFORE_VERB = 25
private const val AFTER_VERB = 20
private const val SENDER_REACH = 30

private val PAYING_VERB =
    wholeWords(
        listOf("pay", "settle", "transfer", "submit", "return", "hand in", "send us") +
            listOf("zahlen", "zahle", "zahlt", "bezahlen", "überweisen", "überweise", "einzahlen", "begleichen") +
            listOf("begleiche", "einreichen", "retournieren", "zurücksenden", "einsenden", "abgeben") +
            listOf("payer", "payez", "régler", "réglez", "verser", "versez", "virer", "virez", "acquitter") +
            listOf("renvoyer", "retourner", "procéder au paiement", "procédez au paiement") +
            listOf("pagare", "paga", "pagate", "va pagato", "vanno pagati", "saldare", "versare", "restituire") +
            listOf("inviare", "arrange(?: your)? payment", "make(?: your| a)? payment", "zahlbar", "payable") +
            listOf("pagabile", "um (?:die )?(?:begleichung|überweisung|zahlung|bezahlung)"),
    )

/** German parts a verb around its date: "geben Sie es bis 29.01. ab", within one sentence. */
private val SPLIT_VERB =
    Regex(
        """(?<![\p{L}])(?:(?:geben|gib|gebt)(?![\p{L}])[^!?]{0,120} ab|""" +
            """(?:reichen|reiche|reicht)(?![\p{L}])[^!?]{0,120} ein|""" +
            """(?:senden|sende|schicken|schicke|schickt)(?![\p{L}])[^!?]{0,120} zuruck)(?![\p{L}])""",
    )

private val ASKING =
    wholeWords(
        listOf("pay", "settle", "transfer", "submit", "return", "send", "reply", "respond", "register") +
            listOf("sign", "confirm", "upload", "complete", "hand in") +
            listOf("\\p{L}{0,12}zahlen", "zahle", "überweisen", "überweise", "begleichen", "begleiche") +
            listOf("einreichen", "retournieren", "zurücksenden", "einsenden", "abgeben", "anmelden", "antworten") +
            listOf("bestätigen", "ausfüllen", "senden sie", "schicken sie", "reichen sie", "geben sie") +
            listOf("melden sie", "anmeldung", "abgabe", "einreichung", "rückmeldung") +
            listOf("payer", "payez", "régler", "réglez", "verser", "versez", "renvoyer", "retourner", "répondre") +
            listOf("répondez", "inscrire", "inscrivez", "confirmer", "confirmez", "envoyer", "envoyez") +
            listOf("transmettre", "transmettez", "procéder au paiement", "procédez au paiement") +
            listOf("pagare", "paga", "pagate", "pagato", "versare", "restituire", "inviare", "invii", "inviate") +
            listOf("rispondere", "rispondi", "iscriversi", "confermare", "conferma", "saldare") +
            listOf("faire parvenir", "fare pervenire"),
    )

/** Words that ask by themselves: "zahlbar bis spätestens". */
private val PAYABLE =
    wholeWords(listOf("zahlbar", "fällig", "payable", "due", "à payer", "à régler", "da pagare", "pagabile"))

/** Beside a word about money these ask for it: "Ihre Zahlung muss bis spätestens eingehen". */
private val ARRIVES = wholeWords(listOf("eingehen", "eintreffen", "erfolgen", "reach us", "received by us"))

/** "Merci de nous renvoyer" is no "nous" that acts: there it is whom to send to. */
private val SENDER =
    Regex(
        """(?<![\p{L}])(?:(?:we|we'll|wir|(?<!de |me |merci |vouloir |pour |veuillez )nous|noi|our team|unser team)""" +
            """(?: [\p{L}']{1,12}){0,2}|will) $""",
    )

private val MAY =
    Regex(
        """(?<![\p{L}])(?<!\d )(?:can|may(?! ?\d)|could|kann|kannst|konnen|konnt|pouvez|peux|peut|pourrez|""" +
            """puoi|puo|potete|potrai)(?![\p{L}])""",
    )

/** Reminders that are worded with "not" and ask all the same. */
private val REMINDERS =
    wholeWords(
        listOf("don't forget", "do not forget", "no later than", "not later than", "nicht später als") +
            listOf("vergessen sie nicht", "nicht vergessen", "n'oubliez pas", "pas plus tard que") +
            listOf("entro e non oltre", "non dimenticare", "non dimentichi"),
    )

private val NEGATION =
    Regex(
        """(?<![\p{L}])(?:not|no|nothing|never|nicht|nichts|kein\p{L}{0,2}|pas|rien|aucune?|non|niente|nulla)""" +
            """(?![\p{L}])|n't""",
    )

private val CONDITION =
    wholeWords(listOf("if", "unless", "in case", "falls", "sofern", "wenn", "si", "se", "s'il", "qualora"))
