package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.text.folded

/** Whether [word] names a code in a sentence about how long something works. */
internal fun Word.namesLifetimeCode(): Boolean = names || text == "codice"

/**
 * Whether the folded [sentence] only warns about the code of the sentence before. A warning about a
 * link moves on to the link, so an "it" after it is not the code.
 */
internal fun warnsOnly(sentence: String): Boolean = WARNING.containsMatchIn(sentence)

private val WARNING =
    Regex(
        // "Do not share this sign-in link" is about the link.
        """(?<![\p{L}])(?:do not|don't|never) (?:share|forward|disclose|give) (?:it|this)""" +
            """(?![\p{L}]| (?:[\p{L}-]{1,14} )?(?:links?|url)(?![\p{L}]))|""" +
            """(?<![\p{L}])(?:keep (?:it|this) (?:secret|private|to yourself)|did(?: not|n't) request (?:it|this)|""" +
            """gib (?:ihn|es|sie) (?:niemals |nie |an niemanden |nicht )?weiter|""" +
            """geben sie (?:ihn|es|sie) (?:niemals |nie |an niemanden |nicht )?weiter|""" +
            """teilen sie (?:ihn|es|sie)|teile (?:ihn|es|sie)|ne le (?:partagez|communiquez|transmettez)|""" +
            """ne la (?:partagez|communiquez|transmettez)|non (?:lo|la) (?:condividere|condivida|comunicare))""" +
            """(?![\p{L}])""",
    )

/** Whether an "it" after this folded [sentence] of these [words] may be the code, and is no link to it. */
internal fun leavesTheCodeSpokenOf(
    sentence: String,
    words: List<Word>,
): Boolean = words.any { it.namesLifetimeCode() } && !LINK_TO_THE_CODE.containsMatchIn(sentence)

/**
 * Whether what [head], the folded words before a lifetime, speaks of may be the code. Only a code
 * word, "it" after words [aboutCode], or no subject at all will do, so a ticket, a pass or a
 * prescription gives the code no lifetime, whatever the mail calls it.
 */
internal fun speaksOfCode(
    head: String,
    aboutCode: Boolean,
): Boolean =
    when {
        // "This email is valid for 5 days" is about the mail, "the code and link" about the code too.
        ABOUT_THE_MAIL.containsMatchIn(head) -> false

        CODE_AND_LINK.containsMatchIn(head) -> true

        LINK_TO_THE_CODE.containsMatchIn(head) -> false

        else -> namesTheCode(head, aboutCode)
    }

private fun namesTheCode(
    head: String,
    aboutCode: Boolean,
): Boolean {
    val subject = words(head).asReversed().firstOrNull { it.text !in MAY_FOLLOW_ITS_SUBJECT } ?: return true
    return subject.namesLifetimeCode() || (subject.text in PRONOUNS && aboutCode)
}

// "Your email code" is the code; "your email is" and "the email expires" speak of the mail.
private val ABOUT_THE_MAIL =
    Regex(
        """^[^\p{L}]*(?:(?:this|diese|dieses|cette|ce|questa|questo) (?:e-?mail|mail|message|nachricht)(?![\p{L}])|""" +
            """(?:the|your) e-?mail(?= *$| (?:is|will|expires|remains|stays)(?![\p{L}])))""",
    )

private val CODE_AND_LINK =
    Regex(
        """(?<![\p{L}])(?:code|codice) (?:and|und|et|e) (?:(?:the|der|den|le|il|a|your) )?""" +
            """(?:sign-?in |login )?\p{L}{0,8}link(?![\p{L}])""",
    )

/** "The link to enter your code", "der Link zur Eingabe des Codes": it ends, and not the code. */
private val LINK_TO_THE_CODE =
    Regex(
        """(?<![\p{L}])(?:\p{L}{0,10}-?links?|lien|enlace) """ +
            """(?:to|for|where|zum|zur|um|pour|ou|per|dove|para|om)(?![\p{L}])[^,;]{0,40}?""" +
            """(?<![\p{L}])(?:codes?|codice|codigo|pin)(?![\p{L}])""",
    )

/** Words for "it", which stand for the code only after words about it. */
private val PRONOUNS = setOf("it", "this", "er", "es", "sie", "ihn", "il", "elle", "lo", "dit", "deze", "hij")

/** What may stand between a subject and how long it works: verbs, fillers, and "we sent you". */
private val MAY_FOLLOW_ITS_SUBJECT: Set<String> =
    listOf(
        "is are be will would can may stays stay remains remain expires expire expired works valid active only just",
        "also still and but for the a an about which that we sent you to your email e mail phone requested received",
        "above below here now enter use type input paste s please",
        "ist sind wird bleibt noch nur auch und aber gilt läuft verfällt ab für die der das den wir ihnen dir per sms",
        "gesendet haben angefordert oben unten gültig geben gib eingeben",
        "est sera reste expire valable valide seulement uniquement et pendant le la les que nous vous avons envoyé",
        "reçu demandé ci dessus dessous",
        "è sarà scade valido solo verloopt geldig es expira caduca válido y é só",
    ).flatMap { it.split(' ') }
        .map { it.folded() }
        .toSet()
