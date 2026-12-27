package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex

/*
 * A deadline is not only money. A later mail takes back a paper or a form that the reader owed when
 * the paper came in, when it is no longer needed, or when the message that asked for it is void.
 */

/**
 * Whether the folded [sentences] of a later mail say that no paper is due any more. A paper that
 * still lacks a page, a signature or a copy stays due.
 */
internal fun saysThePaperIsSettled(sentences: List<String>): Boolean {
    // "Es fehlt keines mehr" says that all are there.
    val said = sentences.map { NONE_MISSING.replace(it, "") }
    return said.none(STILL_WANTED::containsMatchIn) &&
        said.none(ASKED_AGAIN::containsMatchIn) &&
        said.any(::settlesThePaper)
}

/** Whether nothing in the settled [sentences] says more than that a paper came in. */
internal fun saysOnlyThatAPaperCame(sentences: List<String>): Boolean =
    sentences.none { saysItIsNotNeeded(it) || saysTheMessageIsVoid(it) }

/** Whether [text] names a form or another document that is handed in. */
internal fun namesAPaper(text: String): Boolean = A_PAPER.containsMatchIn(text.folded())

private val NONE_MISSING =
    foldedRegex("""(?<![\p{L}])(?:es )?(?:fehlt|fehlen)(?: uns)? (?:keine?[rs]?|nichts)(?: mehr)?(?![\p{L}])""")

/** Whether [text], folded, may hold such a sentence, so that most mails are not read for it. */
internal fun mayTakeBackAPaper(text: String): Boolean = PAPER_STEMS.any { it in text }

private fun settlesThePaper(sentence: String): Boolean =
    !sentence.endsWith('?') &&
        !sentence.isSupposed() &&
        (saysThePaperCame(sentence) || saysItIsNotNeeded(sentence) || saysTheMessageIsVoid(sentence))

/** "We've received your form". A form for money is a bill, and one still on its way has not come. */
private fun saysThePaperCame(sentence: String): Boolean =
    PAPER_CAME.findAll(sentence).any { !sentence.dependsOrIsWished(it.range) } &&
        !ASKED_ABOUT.containsMatchIn(sentence) &&
        // "We've received lots of forms" does not say that the reader's is among them.
        (!SOME_FORMS.containsMatchIn(sentence) || THE_READERS_PAPER.containsMatchIn(sentence)) &&
        !NOT_YET_HERE.containsMatchIn(sentence) &&
        !MONEY_TO_THE_READER.containsMatchIn(sentence) &&
        !OWED_MONEY.containsMatchIn(sentence)

/** "Just upload it" or "an email will do" keeps the paper due in another way. */
private fun saysItIsNotNeeded(sentence: String): Boolean =
    NOT_NEEDED.containsMatchIn(sentence) &&
        !ANOTHER_WAY.containsMatchIn(sentence) &&
        !SOMETHING_ELSE.containsMatchIn(sentence)

/** "Please ignore my message about the slip". A message about another matter says nothing of a paper. */
private fun saysTheMessageIsVoid(sentence: String): Boolean =
    sentence.saysToIgnore(MESSAGE_VOID) &&
        (TOPIC.find(sentence)?.let { A_PAPER.containsMatchIn(sentence.substring(it.range.first)) } ?: true)

/** A form or another document that is handed in. */
internal const val PAPER =
    """(?:(?:forms?|\p{L}{0,14}formulare?n?|\p{L}{0,14}bogen|\p{L}{0,14}anmeldung|\p{L}{0,14}unterlagen|""" +
        """\p{L}{0,14}erklärung|\p{L}{0,14}antrag|\p{L}{0,14}bescheinigung|zettel|\p{L}{0,14}nachweis|""" +
        """einverständnis\p{L}{0,10}|vollmacht|dokumente?|questionnaire|application|slip|consent|declaration|""" +
        """documents?|paperwork|registration|certificate|waiver|formulaire|dossier|autorisation|inscription|""" +
        """attestation|coupon|papiers|modul[oi]|questionario|domanda|dichiarazione|autocertificazione|""" +
        """autorizzazione|iscrizione|document[oi]|documentazione|certificato|tagliando)(?:s|es|n)?)"""

private val PAPER_STEMS =
    listOf("form", "bogen", "meldung", "unterlagen", "erklar", "antrag", "bescheinig", "zettel", "nachweis") +
        listOf("einverstandnis", "vollmacht", "dokument", "question", "application", "slip", "consent") +
        listOf("declaration", "document", "paperwork", "registration", "certificat", "waiver", "dossier") +
        listOf("autorisation", "inscription", "attestation", "coupon", "papier", "modul", "domanda") +
        listOf("dichiarazione", "autorizzazione", "iscrizione", "tagliando", "to send", "to return", "to hand") +
        listOf("rien a", "plus necessaire", "nicht mehr", "non serve", "piu necessario", "alles beisammen") +
        listOf("alles zusammen", "ce qu'il", "abbiamo tutto", "ignore", "disregard", "gegenstandslos", "erledigt") +
        listOf("tenez pas", "tiens pas", "sans objet", "conto", "superat")

private val A_PAPER = foldedRegex("""(?<![\p{L}])$PAPER(?![\p{L}])""")

private const val FEW = """(?: [^ .!?]{1,20}){0,5}?"""

private const val CAME_IN =
    """(?:received|arrived|reached (?:us|me|the office)|is (?:now )?with us|got|eingegangen|eingetroffen|""" +
        """angekommen|erhalten|bekommen|vorliegen|liegt (?:uns |mir )?(?:nun |jetzt |inzwischen )?vor|""" +
        """reçue?s?|arrivée?s?|""" +
        """parvenue?s?|ricevut[oaie]|arrivat[oaie]|pervenut[oaie])"""

private val PAPER_CAME =
    foldedRegex(
        """(?<![\p{L}])(?:$PAPER$FEW $CAME_IN|$CAME_IN$FEW $PAPER|""" +
            """(?:thanks|thank you|danke?|merci|grazie) (?:\p{L}{1,10} ){0,2}?(?:for|für|pour|per)$FEW $PAPER|""" +
            """(?:every|all(?: the)?) (?:\p{L}{1,14} )?$PAPER (?:is|are) (?:now )?in|""" +
            """alle (?:\p{L}{1,14} )?$PAPER sind (?:nun |jetzt )?da|""" +
            """tous les $PAPER sont (?:bien )?là|tutti i $PAPER (?:ci )?sono)""" +
            """(?![\p{L}])""",
    )

private val SOME_FORMS =
    foldedRegex(
        """(?<![\p{L}])(?:lots of|a lot of|plenty of|many|most(?: of the)?|some|several|a number of|viele[sn]?|""" +
            """etliche|einige|zahlreiche|die meisten|beaucoup de|plusieurs|certains|la plupart des|molti|molte|""" +
            """parecchi|alcuni|alcune|diversi|la maggior parte dei) (?:\p{L}{1,14} )?$PAPER(?![\p{L}])""",
    )

private val THE_READERS_PAPER =
    foldedRegex(
        """(?<![\p{L}])(?:yours|(?:your|ihre?[mnrs]?|deine?[mnrs]?|eure?[mnrs]?|votre|ton|ta|il suo|la sua|""" +
            """il vostro) (?:\p{L}{1,14} )?$PAPER)(?![\p{L}])""",
    )

/** "No need to send a packed lunch": what is sent or brought there is named, and is no paper. */
private val SOMETHING_ELSE =
    foldedRegex(
        """(?<![\p{L}])(?:(?:send|return|bring|hand|post|envoyer|renvoyer|fournir|remettre|mandare|inviare|""" +
            """consegnare|portare)(?: (?:us|me|in|nous|ci))? (?:a|an|the|your|any|some|un|une|des|du|de la|le|la|""" +
            """les|uno|una|il|i|gli) (?!(?:[\p{L}'-]{1,20} ){0,3}?(?:$PAPER|thing|one|copy|original|same|""" +
            """attached)(?![\p{L}]))|(?:anything|nothing) to (?:eat|drink|wear)(?![\p{L}]))""",
    )

/** Still to come, or not there. */
private val NOT_YET_HERE =
    foldedRegex(
        """(?<![\p{L}])(?:not|never|nicht|nie|kein\p{L}{0,2}|pas|aucune?|non|nessun\p{L}?|yet|by|until|before|bis|""" +
            """avant|entro|will|wird|werden|sera|sarà|once|sobald|dès|appena|as soon as|no (?:\p{L}{1,14} )?$PAPER|""" +
            """in advance|im voraus|d'avance|par avance|in anticipo)(?![\p{L}])|n't(?![\p{L}])""",
    )

private const val GIVE =
    """(?:send|return|hand|fill|sign|submit|upload|post|bring back|drop off)(?= (?:it|them|anything|back|in|""" +
        """off|out|us|the|this|that|your|a )|[.,!]|$)"""

private const val GEBEN =
    """(?:einreichen|einzureichen|abgeben|abzugeben|(?:zu)?schicken|zu(?:zu)?senden|zurückschicken|""" +
        """zurücksenden|ausfüllen|auszufüllen|unterschreiben|nachreichen)"""

private const val RENDRE = """(?:rendre|envoyer|retourner|fournir|renvoyer|remettre|transmettre|remplir|signer)"""

private const val CONSEGNARE =
    """(?:mandare|mandarci|mandiate|inviare|inviarci|inviate|restituire|consegnare|consegnarci|consegnate|""" +
        """compilare|firmare)"""

private val NOT_NEEDED =
    listOf(
        """no (?:longer any )?need (?:for you )?to $GIVE""",
        """(?:don't|do not|no longer) (?:need|have) to $GIVE""",
        """needn't $GIVE""",
        """nothing (?:for you )?(?:more |else |further )?to (?:send|return|hand|sign|fill|submit|bring back)""",
        """$PAPER(?: [^ .!?]{1,14}){0,3}? (?:is |are )?(?:no longer|not) (?:needed|required|necessary)""",
        """(?:don't|do not|no longer) need (?:the|your) (?:\p{L}{1,14} )?$PAPER""",
        """(?:nicht mehr|nichts mehr)(?: [^ .!?]{1,14}){0,3}? $GEBEN""",
        """$PAPER(?: [^ .!?]{1,14}){0,4}? (?:nicht mehr (?:nötig|erforderlich|brauchen|benötigen)|""" +
            """brauchen wir nicht|benötigen wir nicht)""",
        """(?:brauchen|benötigen) (?:wir )?$PAPER(?: [^ .!?]{1,14}){0,3}? nicht mehr""",
        """wir haben (?:nun |jetzt |inzwischen )?alles (?:beisammen|zusammen|vollständig|komplett)""",
        """(?:plus )?rien (?:d'autre )?à (?:nous )?$RENDRE""",
        """(?:plus (?:nécessaire|la peine)|pas (?:besoin|la peine|nécessaire)|inutile) (?:de |d')?""" +
            """(?:nous |me )?$RENDRE""",
        """$PAPER(?: [^ .!?]{1,14}){0,3}? (?:n'est plus nécessaire|n'est plus à fournir)""",
        """nous avons (?:désormais |maintenant )?tout ce qu'il (?:nous )?faut""",
        """$PAPER(?: [^ .!?]{1,14}){0,3}? non serve più|non serve più(?: [^ .!?]{1,14}){0,2}? $PAPER""",
        """non (?:è|sarà) più necessario(?: che)?(?: ci| mi)? $CONSEGNARE""",
        """non (?:deve|dovete|devi|occorre) più $CONSEGNARE""",
        """non (?:deve|dovete|devi) (?:mandarci|inviarci|consegnarci) (?:più )?(?:nulla|niente)""",
        """abbiamo (?:ormai |già )?(?:tutto quello che ci serve|tutto il necessario)""",
    ).joinedAsWords()

/**
 * Whether this folded sentence says [toIgnore] without a condition and without a "not", as "do not
 * ignore this invoice" has.
 */
internal fun String.saysToIgnore(toIgnore: Regex): Boolean =
    !isSupposed() && toIgnore.findAll(this).any { !DO_NOT.containsMatchIn(take(it.range.last + 1)) }

private const val DISCARDS = """(?:ignore|disregard|bin|delete|discard|shred|throw)"""

/** A "not" before the ignoring or inside it. French and Italian also ask to "take no account" of something. */
private val DO_NOT =
    foldedRegex(
        """(?<![\p{L}])(?:(?:not|never)(?: \p{L}{1,10})? $DISCARDS|nicht(?: \p{L}{1,14})? (?:zu )?ignorieren|""" +
            """n'ignore[rz]|ignorez pas|ne pas ignorer|non ignor(?:i|are|ate))(?![\p{L}])""" +
            // "Don't" holds its "not" inside the word.
            """|n't(?: \p{L}{1,10})? $DISCARDS(?![\p{L}])""",
    )

private val MESSAGE_VOID =
    listOf(
        """(?:ignore|disregard) (?:my|our|the) (?:(?:earlier|last|previous) )?(?:email|e-mail|mail|message|""" +
            """note|letter|reminder)""",
        """(?:meine?|unsere?) (?:nachricht|mail|e-mail|schreiben|brief|erinnerung)(?: [^ .!?]{1,14}){0,6}? """ +
            """(?:gegenstandslos|hat sich erledigt|ignorieren)""",
        """(?:nachricht|mail|schreiben|brief|erinnerung)(?: [^ .!?]{1,14}){0,6}? als gegenstandslos""",
        """(?:ignorier(?:e|t)?|ignorieren sie) (?:bitte )?(?:meine?|unsere?) (?:nachricht|mail|e-mail|schreiben|""" +
            """brief|erinnerung)""",
        """(?:tenez|tiens) pas compte de (?:mon|notre) (?:message|mail|courriel|courrier|rappel)""",
        """(?:mon|notre) (?:message|mail|courriel|courrier|rappel)(?: [^ .!?]{1,14}){0,5}? (?:est )?""" +
            """(?:sans objet|caduc)""",
        """non (?:tenga|tenete|tenga pure|tenere) conto (?:della (?:mia|nostra)|del (?:mio|nostro)) """ +
            """(?:mail|e-mail|email|messaggio|lettera|comunicazione)""",
        """(?:la mia mail|il mio messaggio|la nostra lettera|la nostra comunicazione)""" +
            """(?: [^ .!?]{1,14}){0,5}? (?:superat[oa]|non (?:è|vale) più)""",
    ).joinedAsWords()

private const val ACT = """(?:sign|upload|send|return|submit|scan|complete|fill|hand|bring|email)"""

/** "Please upload it instead", "please sign it and send it back": the paper is wanted after all. */
private val ASKED_AGAIN =
    listOf(
        """(?:please|kindly)(?: \p{L}{1,10})? $ACT""" +
            """(?: (?:it|them)| (?:back )?(?:the|your)(?: \p{L}{1,14})? $PAPER)""",
        """bitte(?: \p{L}{1,14}){0,2} (?:unterschreiben|ausfüllen|hochladen|einreichen|zurückschicken|zurücksenden)""",
        """bitte (?:unterschreib|lad|füll|reich|schick|send)e?n? sie (?:es|ihn|sie|das|die|den)""",
        """(?:veuillez|merci de) (?:le|la|les) (?:signer|remplir|renvoyer|retourner|envoyer|déposer|télécharger)""",
        """(?:si prega di|la preghiamo di) """ +
            """(?:firmar|compilar|caricar|inviar|rispedir|restituir|consegnar)(?:lo|la|li)""",
    ).joinedAsWords()

private fun List<String>.joinedAsWords(): Regex = foldedRegex("""(?<![\p{L}])(?:${joinToString("|")})(?![\p{L}])""")

private const val ABOUT =
    """(?:about|regarding|concerning|wegen|über|zum|zur|au sujet|concernant|à propos|sur|""" +
        """riguardo|a proposito|sull|sul|sulla|sulle|sugli)"""

private val TOPIC = foldedRegex("""(?<![\p{L}])$ABOUT(?![\p{L}])""")

/** What came is a question or a mail about the paper, and not the paper. */
private val ASKED_ABOUT =
    foldedRegex(
        """(?<![\p{L}])(?:question|query|enquiry|inquiry|e-?mail|mail|message|frage|anfrage|rückfrage|nachricht|""" +
            """courriel|demande|messaggio|richiesta)(?: \p{L}{1,10})? $ABOUT(?![\p{L}])""",
    )

private val ANOTHER_WAY =
    foldedRegex(
        """(?<![\p{L}])(?:by (?:post|mail)|in person|just|instead|only|per (?:post|mail)|persönlich|nur|""" +
            """stattdessen|genügt|reicht|par (?:courrier|la poste)|il suffit|suffit|seulement|à la place|""" +
            """per posta|di persona|solo|soltanto|basta|invece)(?![\p{L}])""",
    )

/** A page or a signature that is missing, or a paper that is still to come. */
internal val STILL_WANTED =
    foldedRegex(
        """(?<![\p{L}])(?:missing|fehlt|fehlen|fehlende[rsnm]?|manquant\p{L}{0,2}|il (?:nous )?(?:manque|reste)|""" +
            """manque(?:nt)?|manca(?:no|nte)?|still (?:need|needs|needed|due|required|have to|must)|still to |""" +
            """noch (?:nicht|benötigen|brauchen|fehlt)|aber noch|but still|mais encore|ma ancora|""" +
            """encore (?:besoin|à)|serve ancora|resta da)(?![\p{L}])""",
    )
