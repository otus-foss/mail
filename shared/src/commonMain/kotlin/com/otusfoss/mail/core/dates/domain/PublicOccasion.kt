package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.SAME_SENTENCE
import com.otusfoss.mail.core.text.foldedRegex

/*
 * A shop or a host that waits for whoever comes has no date for its reader: an opening, a sale, a
 * tasting for customers, an open day, a webinar, a stand at a fair. "I'll cook after I close the
 * shop" names none of these, so a shop's word counts only as the place or the purpose of the day.
 */

/** Whether [said], a folded sentence, is about an occasion that anybody may come to. */
internal fun isPublicOccasion(said: String): Boolean =
    PUBLIC.containsMatchIn(said) || (SHOPS_PLACE_OR_DAY.containsMatchIn(said) && !SENDERS_HOME.containsMatchIn(said))

/**
 * Whether one of the [sentences] waits for or invites its reader to such an occasion, named there or in
 * the folded [subject], in a mail that speaks of no booking of the reader's own. A gift for the first
 * customers makes it one wherever the mail says it, and a reader who comes to a shop for a thing of
 * their own has an appointment there.
 */
internal fun waitsForWhoeverComes(
    sentences: List<String>,
    subject: String,
): Boolean {
    val waiting = sentences.filter { WAITS.containsMatchIn(it) && !comesForTheirOwn(it) }
    val mail = sentences + subject
    // "Webinar invitation" over "Free entry for everyone" invites without saying that anybody waits.
    return invitesAnybody(sentences, subject) ||
        (
            waiting.isNotEmpty() &&
                (
                    isPublicOccasion(
                        subject,
                    ) || mail.any(FIRST_COMERS::containsMatchIn) || waiting.any(::isPublicOccasion)
                ) &&
                mail.none(OWN_BOOKING::containsMatchIn)
        )
}

private fun invitesAnybody(
    sentences: List<String>,
    subject: String,
): Boolean =
    isPublicOccasion(subject) &&
        sentences.any(OPEN_TO_ALL::containsMatchIn) &&
        (sentences + subject).none { OWN_BOOKING.containsMatchIn(it) || SENDERS_HOME.containsMatchIn(it) }

private val OPEN_TO_ALL =
    foldedRegex(
        """(?<![\p{L}])(?:free (?:entry|admission)|entry is free|open to (?:all|everyone|anyone|the public)|""" +
            """(?:everyone|all) (?:is |are )?welcome|eintritt frei|entrée (?:libre|gratuite)|""" +
            """ingresso (?:libero|gratuito))(?![\p{L}])""",
    )

/** "For the fitting of your dress", "um Ihr Velo abzuholen", and not "to pick up your free gift". */
private fun comesForTheirOwn(said: String): Boolean =
    FOR_THEIR_OWN.containsMatchIn(said) && !PUBLIC.containsMatchIn(said) && !LURE.containsMatchIn(said)

private val PUBLIC =
    foldedRegex(
        """(?<![\p{L}])(?:webinar\p{L}{0,4}|neueröffnung|tag der offenen tür|portes ouvertes|porte aperte|""" +
            """open (?:day|house|evening)|info(?:rmation)? evening|infoabend|soirée d'information|""" +
            """serata informativa|vente privée|private sale|sonderverkauf|kunden(?:anlass|apéro|abend|tag)|""" +
            """customer (?:evening|event|day)|soirée clients|serata clienti|(?:rabatt|discount|rabais|sconto)""" +
            """\p{L}{0,4}|\d{1,2} ?% off|entrée (?:libre|gratuite)|free (?:entry|admission)|eintritt frei|""" +
            """ingresso (?:libero|gratuito)|(?:stand|booth) \d{1,4})(?![\p{L}])""",
    )

/** "For the first 50 customers", "die ersten 20 Gäste": no one of them is meant. */
private val FIRST_COMERS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:first|ersten|primi) \d{1,4} """ +
            """(?:kunden|gäste|besucher|customers|guests|visitors|clienti|visitatori)|""" +
            """\d{1,4} premi(?:ers|ères) (?:clients|visiteurs))(?![\p{L}])""",
    )

private const val VENUE = "shop|store|boutique|branch|showroom|filiale|negozio|magasin|succursale|stand"

private const val OCCASION =
    "launch|opening|sales?|tasting|eröffnung|ausverkauf|schlussverkauf|ouverture|soldes|vente|dégustation|" +
        "degustation|apertura|inaugurazione|saldi|degustazione|présentation|präsentation|presentazione|" +
        "collection|kollektion|collezione"

/** "Our new store", "in negozio", "zur Degustation": where a shop waits, or what for. */
private val SHOPS_PLACE_OR_DAY =
    foldedRegex(
        """(?<![\p{L}])(?:(?:our|unser\p{L}{0,2}|notre|nos|nostr\p{L}) (?:\p{L}{1,14} )?(?:\p{L}{1,14} )?""" +
            """(?:$VENUE|$OCCASION|geschäft|laden|atelier)|""" +
            """(?:in|im|en|at|à|au|al|allo|nel|nella) (?:the |der |dem |la |le )?(?:\p{L}{1,14} )?(?:$VENUE)|""" +
            """(?:zur|zum|for|to|per|pour|à|alla|all') ?(?:the |die |den |der |das |la |le |l')?""" +
            """(?:\p{L}{1,14} )?(?:$OCCASION))(?![\p{L}])""",
    )

/** One person's home, where a shop's word is only talk. */
private val SENDERS_HOME =
    foldedRegex(
        """(?<![\p{L}])(?:bei mir|zu mir|chez moi|à la maison(?! d)|da me|at mine|at my (?:place|flat|house))""" +
            """(?![\p{L}])""",
    )

private val FOR_THEIR_OWN =
    foldedRegex(
        """(?<![\p{L}])(?:to|for|zur|zum|für|um(?! \d)|pour|per)(?![\p{L}])$SAME_SENTENCE{0,40}?""" +
            """(?<![\p{L}])(?:your|ihre?[mnrs]?|deine?[mnrs]?|eure?[mnrs]?|votre|vos|ton|ta|tes|""" +
            """su[oaie]i?|tu[oaie]i?|vostr[oaie]) \p{L}""",
    )

/** What brings whoever comes to a shop, though it is said to be theirs. */
private val LURE =
    foldedRegex(
        """(?<![\p{L}])(?:$OCCASION|gifts?|vouchers?|treats?|friends|offers?|geschenk\p{L}{0,2}|gutscheine?|""" +
            """schnäppchen|freunden?|familien?|angebote?|cadeaux?|bons?|ami(?:e|es|s)?|famille|offres?|""" +
            """omaggi?o?|regal[oi]|buon[oi]|amic(?:i|he)|famiglia|offert[ae]|family)(?![\p{L}])""",
    )

private val WAITS =
    foldedRegex(
        """(?<![\p{L}])(?:(?:ti|vi|la) (?:aspett|invit)\p{L}{1,6}|(?:t'|vous )(?:attend|invit)\p{L}{0,5}|""" +
            """au plaisir de (?:te|vous)|expecting you|(?:you're|you are)(?: all)? (?:expected|invited)|""" +
            """forward to (?:seeing|welcoming) you|see you|(?:erwarten|freuen uns auf) (?:dich|euch|sie)|""" +
            """(?:laden?|lade) (?:wir )?(?:dich|euch|sie)|wir feiern|we(?:'re| are) celebrating|""" +
            """still (?:on|good) for|es bleibt dabei|abgemacht|comme (?:prévu|convenu)|come d'accordo|""" +
            """as (?:we )?(?:agreed|planned))(?![\p{L}])""",
    )

/** "Your appointment", "you're registered": the reader has something of their own there. */
private val OWN_BOOKING =
    foldedRegex(
        """(?<![\p{L}])(?:(?:your|ihre?[mn]?|deine?[mn]?|eure?[mn]?|votre|vos|ton|la (?:tua|sua)|""" +
            """il (?:tuo|suo)|i (?:tuoi|suoi)) (?:\p{L}{1,14} )?(?:booking|appointment|reservation|""" +
            """registration|tickets|buchung|termin|reservierung|anmeldung|rendez-vous|inscription|billets|""" +
            """prenotazione|appuntamento|iscrizione|biglietti)|""" +
            """(?:you're|you are|you have been|you've been) """ +
            """(?:booked|registered|confirmed|signed up|down for)|""" +
            """booked you|you(?: have|'ve)? (?:booked|registered|signed up)|""" +
            """(?:du bist|sie sind|ihr seid)(?![\p{L}])$SAME_SENTENCE{0,70}?(?<![\p{L}])""" +
            """(?:angemeldet|eingetragen|vorgemerkt|gebucht)|""" +
            """vous (?:êtes|avez été) (?:bien )?inscrit\p{L}{0,2}|""" +
            """(?:è|sei|siete) (?:iscritt|prenotat)\p{L})(?![\p{L}])""",
    )
