package com.otusfoss.mail.core.codes.domain

import com.otusfoss.mail.core.text.folded

/** Whether [word] names a code in a sentence about how long something works. */
internal fun Word.namesLifetimeCode(): Boolean = names || text == "codice"

/**
 * Whether what [head], the folded words before a lifetime, speaks of may be the code. Only a code
 * word, "it" after words [aboutCode], or no subject at all will do, so a ticket, a pass or a
 * prescription gives the code no lifetime, whatever the mail calls it.
 */
internal fun speaksOfCode(
    head: String,
    aboutCode: Boolean,
): Boolean {
    val subject = words(head).asReversed().firstOrNull { it.text !in MAY_FOLLOW_ITS_SUBJECT } ?: return true
    return subject.namesLifetimeCode() || (subject.text in PRONOUNS && aboutCode)
}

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
