package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.closingGroup
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/*
 * A request beside a limit asks, whatever its verb is: "please countersign it by", "veuillez
 * déposer … avant le". What does not ask is the little a reader is lured to or merely told.
 */

/**
 * Whether [sentence], folded, holds a request or a duty of the reader's whose act is to be done by
 * the date that the phrase at [place] leads to.
 */
internal fun isRequested(
    sentence: String,
    place: Int,
): Boolean {
    val said = NOTE.replace(sentence) { " ".repeat(it.value.length) }
    // A question asks by its own words: "Können Sie …?" opens like a command and is none.
    val commands = if (said.trimEnd().endsWith('?')) emptySequence() else COMMANDS.findAll(said)
    val requests = REQUESTS.findAll(said).map { it.range } + commands.map { it.closingGroup }
    return requests.any { request -> asksFor(said, request, place) }
}

/** Whether nothing between [request] and the limit at [place] makes it somebody else's act. */
private fun asksFor(
    said: String,
    request: IntRange,
    place: Int,
): Boolean {
    val from = minOf(request.first, place)
    val toLimit = said.substring(from, maxOf(request.last + 1, place))
    val clause = CLAUSE_STOP.find(said, maxOf(request.last + 1, place))?.range?.first ?: said.length
    // A "please" behind the limit asks for a verb that stands before both.
    val verb = if (request.first > place) clauseStart(said, place) else from
    val whole =
        said.substring(
            verb,
            IF_THEY_CAN
                .find(said, place)
                ?.range
                ?.first
                ?.coerceAtMost(clause) ?: clause,
        )
    val between = if (request.first < place) said.substring(request.last + 1, maxOf(request.last + 1, place)) else ""
    // A semicolon ends what is said, so a request and a day on its two sides do not belong together.
    return ';' !in said.substring(from, maxOf(request.first, place)) &&
        !LURES.containsMatchIn(whole) &&
        isDoneByThen(said, request, place) &&
        !SENDER_ACTS.containsMatchIn(toLimit) &&
        !TELLS_ANOTHER.containsMatchIn(toLimit) &&
        !REFUSES.containsMatchIn(between)
}

/** Where the clause that holds [place] starts. */
internal fun clauseStart(
    said: String,
    place: Int,
): Int = said.lastIndexOfAny(charArrayOf(',', ';', ':'), place) + 1

/** "Let us know by Friday if you can come": what the reader may do is no lure. */
private val IF_THEY_CAN =
    Regex(""" (?:(?:if|whether) you(?: can| could| will|'ll| are|'re)|ob (?:du|ihr|sie)) """)

/** German puts "Sie" behind the verb and French ends it in "ez"; "können Sie" grants. */
private val COMMANDS =
    foldedRegex(
        """(?:^|[;:!?,.] )[-*•|>· ]{0,4}((?!$GRANTING)(?:\p{L}{3,20}(?:en|ern|eln) sie|""" +
            """(?!chez|assez|nez|rez)\p{L}{3,20}ez|""" +
            // "Faites" ends in "es". Only a paper or a payment is made by a day.
            """faites(?= (?:votre|vos) (?:déclaration|demande|inscription|paiement|virement|versement)))""" +
            """(?![\p{L}]))""",
    )

private const val GRANTING =
    "(?:können|könnten|dürfen|dürften|wollen|möchten|haben|hätten|werden|würden|sollten|brauchen|sind|waren) "

private val CLAUSE_STOP =
    Regex(
        """[;!?]|, |\. (?!\d)| (?:and|und|et) |""" +
            // What the act is good for is no part of it: "so the kitchen can order in".
            """ (?:so that|so (?:we|the|they|it)|damit|sodass|afin que?|pour que|cosi|in modo) """,
    )

/** "Please do not submit after": the request is one to leave something be. */
private val REFUSES =
    Regex("""(?<![\p{L}])(?:not|never|nicht|kein\p{L}{0,2}|ne pas|non)(?![\p{L}])|n't""")

/** "Please note we will send it by": the day is the sender's. */
private val SENDER_ACTS =
    Regex(
        """(?<![\p{L}])(?:we(?: will|'ll| are|'re)|wir werden|nous (?:allons|serons)|""" +
            """(?<!you )(?<!sie )(?:will|wird|werden|sera|seront|sara|saranno))(?![\p{L}])""",
    )

/** "Order by Friday" lures one, and "pay for your order by Friday" speaks of one that is placed. */
internal const val TO_ORDER = """(?<!for )(?<!for your )(?<!for the )order"""

/** What a reader is lured to, or only told, and what calls the whole thing off. */
internal val LURES =
    wholeWords(
        // English
        listOf(TO_ORDER, "book (?:a|an|your|now|online|early|ahead|in)", "buy", "shop", "save", "redeem", "claim") +
            listOf("use (?:your|our|the) (?:code|voucher|discount|points|credit|offer)", "enjoy", "visit", "arrive") +
            listOf("apply (?:now|today|online)", "postule[rz]", "bewerben", "candidat(?:i|ati|evi)", "come", "object") +
            listOf("widersprech(?:en|e)", "widerrufen", "join", "explore", "discover", "try", "watch", "read") +
            listOf("listen", "check out", "hurry", "grab") +
            listOf(
                "get (?:yours(?! (?:to|in)(?![\\p{L}]))|your (?:tickets|copy|discount|voucher|free))",
                "upgrade",
                "allow",
                "expect",
            ) +
            listOf("be (?:aware|advised|patient)", "bear (?:in mind|with)", "find (?:attached|enclosed|below)") +
            listOf("see", "cancel", "vote", "donate", "win", "take part", "hesitate", "contact us if") +
            listOf("(?:collect|pick up) (?:your |the )?(?:parcel|package|order)") +
            // German
            listOf(
                "bestell(?:en|e|t)",
                "buchen",
                "kauf(?:en|e|t)",
                "spar(?:en|t)",
                "spare (?:jetzt|dir|bis|\\d{1,3} ?%)",
                "sichern",
                "einlösen",
                "nutzen",
            ) +
            listOf("genie(?:ss|ß)en", "besuchen", "ankommen", "entdecken", "freuen", "profitieren", "erleben") +
            listOf("feiern", "shoppen", "kündigen", "stornieren", "abstimmen", "spenden", "gewinnen", "sehen") +
            listOf("probieren", "ausprobieren", "testen") +
            listOf("rechnen sie", "haben", "werden", "seien", "lassen sie sich", "holen sie sich", "schenken") +
            // French
            listOf("commande[rz]", "réserve[rz]", "achete[rz]", "profite[rz]", "économise[rz]", "visite[rz]") +
            listOf("arrive[rz]", "annule[rz]", "résilie[rz]", "vote[rz]", "gagne[rz]", "prévoir", "prévoyez") +
            listOf("comptez", "découvr(?:ir|ez)", "bénéficie[rz]", "savourez", "célébrez", "offrez") +
            listOf("essaye[rz]", "teste[rz]", "goûte[rz]") +
            // Italian
            listOf("ordina(?:re|te)?", "prenota(?:re|te)?", "acquista(?:re)?", "comprare", "risparmia(?:re|te)?") +
            listOf("riscattare", "approfitta(?:re|te)?", "visitare", "arrivare", "annullare", "disdire", "votare") +
            listOf("donare", "vincere", "scopri(?:re|te)?", "considerare", "prevedere") +
            listOf("provare", "provate", "assaggiare"),
    )
