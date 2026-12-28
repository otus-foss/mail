package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.folded
import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.wholeWords

/**
 * Whether the visit a sentence names is the reader's: it speaks to them, or it confirms, reminds or
 * invites, and it does not give the visit to somebody else. [said] is the folded sentence,
 * [written] is the same as the sender wrote it, where "Sie" and "Ihr" differ from "sie" and "ihr",
 * and [subject] is the mail's.
 */
internal fun isTheReadersVisit(
    said: String,
    written: String,
    context: SourceContext,
): Boolean =
    isBroughtByTheReader(said, written, context) || isAboutTheReader(said, written) ||
        (isStatedOfTheirs(said, context) && !isSomebodyElses(said, written))

private fun isAboutTheReader(
    said: String,
    written: String,
): Boolean {
    val addressed =
        speaksToTheReader(said, written) || CONFIRMING.containsMatchIn(said) || SOMEBODY_DOWN.containsMatchIn(said)
    return addressed && !isSomebodyElses(said, written)
}

/** Whether the sentence addresses its reader. */
internal fun speaksToTheReader(
    said: String,
    written: String,
): Boolean = READER.containsMatchIn(OWN_BOOKING.replace(said, " ")) || FORMAL.containsMatchIn(written)

/**
 * A pet or a child is named where the reader would be: "Biscuit's appointment" in the subject, and
 * a sentence that looks forward to seeing them, or one that confirms their visit in a mail that asks
 * the reader to bring something or to say when they cannot come.
 */
private fun isBroughtByTheReader(
    said: String,
    written: String,
    context: SourceContext,
): Boolean {
    val match = BROUGHT.find(written) ?: return false
    val (confirmed, awaited) = match.destructured
    val name = confirmed.ifEmpty { awaited }.folded()
    return (awaited.isNotEmpty() || context.words.attends) &&
        booksByName(context.subject, name) &&
        !isSomebodyElsesVisit(said)
}

private fun booksByName(
    subject: String,
    name: String,
): Boolean = BOOKS.findAll(subject).any { match -> match.groupValues.drop(1).any { it == name } }

private val BROUGHT =
    Regex(
        """(?:[Cc]onfirm(?: that)?|[Bb]est(?:ä|ae)tigen,? dass|[Cc]onfirmons que|[Cc]onfermiamo che) """ +
            """(\p{Lu}\p{Ll}{1,20}) (?:has |is |hat |a |ha )|""" +
            """(?:looking forward to|look forward to) (?:seeing|welcoming) (\p{Lu}\p{Ll}{1,20})(?![\p{L}])""",
    )

/** The name a subject calls booked: "Pepper is booked in", "Biscuit's appointment", "Termin für Bello". */
private val BOOKS =
    foldedRegex(
        """(?<![\p{L}])(?:(\p{L}{2,20})(?:'s (?:appointment|booking|visit|check-?up|lesson)| is booked)|""" +
            """(?:termin für|rendez-vous (?:de|pour)|appuntamento (?:di|per)) (\p{L}{2,20}))(?![\p{L}])""",
    )

/** "My appointment has been moved": the sender's own visit, or that of somebody they speak of. */
internal fun isSomebodyElsesVisit(said: String): Boolean = SOMEBODY_ELSES_THING.containsMatchIn(said)

/** Whether the sentence gives what it names to somebody who is not the reader. */
internal fun isSomebodyElses(
    said: String,
    written: String,
): Boolean =
    isSomebodyElsesVisit(said) ||
        SOMEBODY_HAS_IT.containsMatchIn(said) ||
        ANOTHER_PERSON.containsMatchIn(COMPANION.replace(said, " ")) ||
        NAMED_POSSESSOR.containsMatchIn(written)

private val READER =
    wholeWords(
        listOf("you", "your", "yours", "you're", "you've", "you'll", "you'd") +
            listOf("dich", "dir", "dein\\p{L}{0,2}", "euch", "euer", "eure\\p{L}?") +
            listOf("du (?:bist|hast|kommst|wirst|kannst|musst)", "(?:bist|hast|kommst) du") +
            listOf("vous", "votre", "vos", "toi", "ton", "ta", "tes", "tu") +
            listOf("tuo", "tua", "tuoi", "tue", "suo", "sua", "vostr\\p{L}", "ti", "vi", "da te", "da voi"),
    )

/** "J'ai rendez-vous chez le dentiste": the "vous" of the word is no address. */
private val OWN_BOOKING =
    foldedRegex("""(?<![\p{L}])j'(?:ai|avais)(?: (?:pris|un|mon|aussi|déjà)){0,3} rendez-vous(?![\p{L}])""")

/** German and Italian address a reader with a capital. */
private val FORMAL = Regex("""(?<![\p{L}])(?:Sie|Ihr|Ihre[mnrs]?|Ihnen|Lei|La (?:aspettiamo|informiamo))(?![\p{L}])""")

/** Openings that confirm, remind or invite, and words that say the booking is settled. */
private val CONFIRMING =
    foldedRegex(
        """(?<![\p{L}])(?:confirm|reminder|remind|reserved|booked|scheduled|invit|bestätig|erinner|gebucht|""" +
            """reserviert|vereinbart|eingeladen|einladung|rappel|convoc|confirmee?|reservee?|conferm|""" +
            """confermat|ricord|promemoria|prenotat|fissat|wir sehen uns)""",
    )

/** "His appointment", "my visit", "mein Termin": somebody else's, the sender's own too. */
private val SOMEBODY_ELSES_THING =
    Regex(
        """(?<![\p{L}])(?:his|her|their|my|mein\p{L}{0,2}|sein[e]?[mnrs]?|mon|ma|mes|son|ses|leurs?|mio|mia)""" +
            """ (?:\p{L}{1,14} ){0,2}(?:${THING_PATTERN})""",
    )

private const val RELATIVE =
    "gran|granny|grandma|grandpa|grandad|oma|opa|mama|papa|mutti|vati|maman|mamie|papi|nonna|nonno|mamma"

/** "Dad has an appointment", "Anna hat einen Termin", and the sender's own: "I'm booked on". */
private val SOMEBODY_HAS_IT =
    Regex(
        """(?<![\p{L}])(?:(?:he|she|mum|mom|dad|er|elle|""" +
            // The reader is "Sie haben", so "sie hat" is somebody else.
            """lui|$RELATIVE) (?:has|hat|a|ha)|sie hat|i(?:'m| am) (?:booked|flying)(?! you)|""" +
            """ich bin (?:gebucht|angemeldet|eingeladen)|je suis (?:inscrit|convoque)\p{L}{0,2})(?![\p{L}])""",
    )

/** "For you and your sister", "with your mother": the reader is there too. */
private val COMPANION =
    foldedRegex(
        """(?<![\p{L}])(?:with|and|mit|und|avec|et|con|e) """ +
            """(?:your|ihre?[mnrs]?|deine?[mnrs]?|eure?[mnrs]?|votre|ton|ta|""" +
            """vostr[oa]|su[oa]|tu[oa]) (?:(?:big|little|older|younger) )?[\p{L}-]{3,20}""",
    )

/** "An electrician for your neighbour": the reader's word, somebody else's visit. A child is theirs. */
private val ANOTHER_PERSON =
    wholeWords(
        listOf("(?:your|the) (?:neighbou?rs?|tenants?|landlord|colleagues?|boss|mum|mom|dad|mother|father)") +
            listOf("your (?:(?:big|little|older|younger) )?(?:brother|sister|aunt|uncle|cousin)") +
            listOf("your grand(?:mother|father|ma|pa)") +
            listOf("your (?:son|daughter|mother|father|brother|sister)-in-law") +
            listOf("(?:ihre?[mnrs]?|deine?[mnrs]?|eure?[mnrs]?) (?:bruders?|schwester|tante|onkels?|cousine?s?)") +
            listOf("(?:ihre?[mnrs]?|deine?[mnrs]?|eure?[mnrs]?) (?:gross(?:mutter|vaters?)|schwieger\\p{L}{4,8})") +
            listOf("(?:votre|ton|ta) (?:frère|soeur|sœur|tante|oncle|cousine?|grand-(?:mère|père)|beau-\\p{L}{4,5})") +
            listOf("(?:vostro|vostra|suo|sua|tuo|tua) (?:fratello|sorella|zi[oa]|cugin[oa]|nonn[oa]|cognat[oa])") +
            listOf(
                "your (?:parents(?!'? evening)|flatmate|friend)",
                "(?:ihre?[mnr]?|deine?[mnr]?|eure?[mnr]?) nachbar\\p{L}{0,3}",
            ) +
            listOf("(?:ihre?[mnr]?|deine?[mnr]?|eure?[mnr]?) (?:mieter|kolleg|eltern|mutter|vater|chef)\\p{L}{0,3}") +
            listOf("(?:votre|ton|ta|vos|tes) (?:voisine?s?|locataires?|collègues?|parents|mère|père)") +
            listOf("(?:vostro|vostra|suo|sua|tuo|tua) (?:vicin[oa]|inquilin[oa]|collega|madre|padre)") +
            listOf("(?:vostri|suoi|tuoi) (?:vicini|genitori|colleghi)") +
            // A home beside the reader's is not theirs.
            listOf("(?:opposite|above|below|next to|beside) (?:you|yours)") +
            listOf("(?:über|unter|neben|gegenüber) (?:ihnen|dir)") +
            listOf("(?:au-dessus|en dessous|à côté) (?:de chez (?:vous|toi)|du vôtre|de la vôtre)") +
            listOf("(?:sopra|sotto|accanto a) (?:il suo|il vostro|il tuo|lei|voi|te)"),
    )

/** "Mr Brown's visit", "Tom's lesson"; not "your dentist's appointment". */
private val NAMED_POSSESSOR =
    Regex(
        """(?<![Yy]our )(?<![\p{L}])(?!(?:Today|Tomorrow|Here|That|It|Let|What|There)')""" +
            """(?:\p{Lu}\p{L}{1,20}|[Mm]um|[Mm]om|[Dd]ad)'s (?:\p{Ll}{1,14} ){0,2}""" +
            """(?:$ENGLISH_THING_PATTERN)|""" +
            """(?<![\p{L}])\p{Lu}(?<!\bLei |\bSie |\bVous |\bTu )\p{L}{1,20} (?:has (?:a|""" +
            """an|his|her)|hat (?:einen|ein|seine\p{L})|""" +
            """ha (?:il suo|la sua|un)|ha appuntamento|a (?:son|sa|un|une|rendez-vous)) |""" +
            // A name that has just been given something: "Samuele ha ottenuto", "Lena hat … bekommen".
            """(?<![\p{L}])\p{Lu}(?<!\bLei |\bSie |\bVous |\bTu )\p{L}{1,20} (?:has (?:got|received|""" +
            """landed|been (?:given|offered))|ha (?:ottenuto|ricevuto|avuto)|a (?:obtenu|reçu|décroché)|""" +
            """hat (?:den|die|das|einen|eine|ein) $SAME_SENTENCE{0,60}?(?:bekommen|erhalten|gekriegt))(?![\p{L}])|""" +
            // "Le premier cours de Julie est": activities are written small in French and Italian.
            """(?<![\p{L}])(?:cours|leçon|lezione|entretien|colloquio|[Ss]tunde|[Uu]nterricht) (?:de |di |d'|von )""" +
            """\p{Lu}\p{Ll}{1,20} (?:est|a lieu|aura lieu|è|si terrà|sarà|ist|findet)(?![\p{L}])|""" +
            """(?<![\p{L}])(?:dass|que|che) (?:(?:Herr|Frau|Monsieur|Madame) )?""" +
            """(?!(?:Sie|Ihr|Vous|Lei|La|Il|Le)(?![\p{L}]))\p{Lu}\p{Ll}{1,20} (?:am|um|einen|eine|ein|a|ha) """,
    )
