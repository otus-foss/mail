package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import kotlinx.datetime.LocalDate

/*
 * "Donnerstag klappt doch nicht", "Thursday isn't going to work": a later mail that says no to a day
 * takes the visit back with no word for calling off. Only small words may stand between the day and
 * the "no", so "am Donnerstag geht der Lift nicht" leaves the visit.
 */

/** Whether the folded [sentence] says that a day it names does not work out for the visit. */
internal fun saysTheDayFails(sentence: String): Boolean {
    if (!mayFailADay(sentence)) return false
    val said = withEachDaySpoken(ASKS_AFTERWARDS.replace(sentence, ""))
    return !said.endsWith('?') && DAY_FAILS.any { it.containsMatchIn(said) } && !said.isSupposed()
}

/** [sentence] with each day it names read as "today", also "the 28th", which has no month. */
internal fun withEachDaySpoken(sentence: String): String = A_BARE_DAY.replace(sentence.withDaysSpoken(), "today")

/** Whether [text], folded, may hold such a sentence, so that most mails are not read for it. */
internal fun mayFailADay(text: String): Boolean = NEGATION_STEMS.any { it in text }

/**
 * Whether the folded [sentence] says that the sender's place is closed on a day it names with no date,
 * or until further notice.
 */
internal fun isClosedThen(sentence: String): Boolean =
    saysClosed(sentence) && (ON_A_DAY.containsMatchIn(sentence) || FOR_NOW.containsMatchIn(sentence))

private fun saysClosed(sentence: String): Boolean =
    CLOSED_THEN.containsMatchIn(sentence) &&
        !LEAVES_THE_PLACE_OPEN.containsMatchIn(sentence) &&
        !CLOSES_NO_PLACE.containsMatchIn(sentence) &&
        !sentence.endsWith('?') &&
        !sentence.isSupposed()

/** The days on which the sender's place is closed. A closed car park or a closed afternoon leaves the visit. */
internal fun closedDays(
    sentences: List<Said>,
    arrived: LocalDate,
): List<LocalDate> =
    sentences
        .filter { saysClosed(it.words) }
        .flatMap { it.days }
        .flatMap { daysNamed(it.date, arrived).orEmpty() }

private val NEGATION_STEMS =
    listOf("n't ", " not ", " no longer ", "cannot", " nicht", " pas", " plus", " non ") +
        listOf("pas de ", "plus de ", "no ", "kein", "niente", "nessun") +
        listOf("shut", "close", "schlossen", " zu", "ferme", "chius")

/** "The 28th", "am 28.", "le 28", with no month. */
private val A_BARE_DAY =
    foldedRegex(
        """(?<![\p{L}])(?:the \d{1,2}(?:st|nd|rd|th)|(?:der|den|am) \d{1,2}\.|(?:le|il) \d{1,2}(?! ?h))""" +
            """(?=[ ,.!]|$)""",
    )

/** A sentence, a clause or a reason ends what is said of the day. */
private const val ENDS =
    """(?= ?(?:[.,;:!]|$| - )| (?:and|but|so|because|as|und|weil|da|aber|et|mais|car|e|ma|perché)(?![\p{L}]))"""

private const val EN_NO = """(?:isn't|is not|won't|will not|doesn't|does not|is no longer|no longer)"""
private const val EN_CANNOT_DO =
    """(?:can't|cannot|can not|can no longer|won't(?: be able to)?|will not(?: be able to)?|""" +
        """(?:'m|'re|am|are) (?:not able|unable|not going to be able|no longer able) to)"""
private const val EN_SMALL =
    """(?: (?:now|actually|really|just|sadly|unfortunately|after all|any more|anymore|for (?:me|us)))"""

private const val DE_SMALL =
    """(?: (?:bei|mir|uns|ich|wir|es|das|leider|nun|jetzt|doch|also|gar|überhaupt|sicher|wohl|am|an|den))"""
private const val DE_VERB =
    """(?:klappt|geht|passt|wird|ist|bin|sind|kann|können|schaff(?:e|en|t)|komme|kommen|kommt)"""
private const val DE_NO =
    """nicht(?: mehr)?(?: (?:möglich|zu (?:ihnen|dir|euch)|kommen|klappen|gehen|da|dabei|arbeiten|sein)){0,2}$ENDS"""

private const val FR_SMALL =
    """(?:,? (?:je|nous|on|ça|cela|ce|il|malheureusement|finalement|en fait))"""
private const val FR_NO = """(?:ne |n')(?:\p{L}{1,14} ){1,3}?(?:pas|plus)(?: \p{L}{2,14}ment)?"""
private const val FR_DO =
    """(?: (?:être|aller|venir|possible|faisable|disponible|libre|là|le faire|y arriver|marcher|convenir))"""

private const val IT_SMALL = """(?:,? (?:purtroppo|io|noi|però|alla fine|mi dispiace ma))"""
private const val IT_NO =
    """non(?: ci| ce la| mi)? (?:riesco|riusciamo|posso|possiamo|potrò|potremo|va|sarà|è|faccio|facciamo|sarò|""" +
        """saremo|sono|siamo|funziona)"""
private const val IT_DO = """(?: (?:più|possibile|bene|venire|proprio|disponibil[ei]))"""

/** A second or another one, or a free one: the reader's own stays. */
private const val ONE_MORE =
    """(?:earlier|later|other|free|second|further|more|extra|additional|available|früher|später|ander|frei|zweit|""" +
        """weiter|zusätzlich|autre|deuxième|libre|altr|liber|ulterior)"""

private val DAY_FAILS =
    listOf(
        """$NAMED_DAY(?: it)?$EN_SMALL? $EN_NO(?: really| actually)?(?: going to)?(?: be)?(?: \p{L}{2,14}ly)? """ +
            """(?:work(?:s|ing)?(?: out)?|possible|happen(?:ing)?|doable|an option)$EN_SMALL*$ENDS""",
        """$EN_CANNOT_DO (?:make|manage|do|come|make it|be there|(?:get|come) to you|reach you|(?:do|see|""" +
            """take) any \p{L}{3,14})(?: over| round)?""" +
            """(?: on| for)?(?: the)? $NAMED_DAY(?: morning| afternoon| evening)?$EN_SMALL*$ENDS""",
        """$NAMED_DAY(?: (?:vormittag|nachmittag|morgen|abend))? $DE_VERB$DE_SMALL{0,5}? $DE_NO""",
        """$DE_VERB$DE_SMALL{0,6}? $NAMED_DAY$DE_SMALL{0,4}? $DE_NO""",
        """$NAMED_DAY$FR_SMALL{0,3}? $FR_NO$FR_DO{0,2}$ENDS""",
        """$FR_NO (?:être |venir |vous recevoir |vous voir |disponible |libre |là |passer )+(?:le |pour )?""" +
            """$NAMED_DAY$ENDS""",
        """$NAMED_DAY$IT_SMALL{0,2}? $IT_NO$IT_DO{0,3}$ENDS""",
        """$IT_NO$IT_DO{0,2}(?: il| per)? $NAMED_DAY$ENDS""",
        // "Pas de cours demain", and not "no earlier appointment on Wednesday" or "je n'ai plus de rendez-vous".
        """(?:no|(?<!n'ai )(?<!n'avons )(?:pas|plus) de|kein(?:e|en|er)?|niente|nessun[oa]?) """ +
            """(?:(?!$ONE_MORE)\p{L}{1,12} )?(?:unterricht|training|""" +
            """$CALLED_OFF_THING)(?: on| am| le| il)? $NAMED_DAY$ENDS""",
    ).map { foldedRegex("""(?<![\p{L}])(?:$it)""") }

/**
 * "Le docteur a dû annuler la journée de mardi": what is called off is a whole day, so the visit on it
 * goes, whoever's name stands before it.
 */
internal fun callsOffTheWholeDay(sentence: String): Boolean =
    A_WHOLE_DAY.containsMatchIn(sentence) && CALLING.containsMatchIn(sentence)

private val A_WHOLE_DAY =
    foldedRegex(
        """(?<![\p{L}])(?:(?:all of|the whole of) (?:this |next )?$NAMED_DAY|""" +
            """all (?:(?:of )?(?:his|her|the|our) )?appointments (?:on|for) $NAMED_DAY|""" +
            """den ganzen $NAMED_DAY|den $NAMED_DAY(?= (?:leider )?(?:komplett )?(?:absagen|abgesagt))|""" +
            """(?:alle(?:n)? termine|die (?:ganze )?sprechstunde) (?:am|vom|für) $NAMED_DAY|""" +
            """la journée (?:de|du) $NAMED_DAY|(?:tous les|toutes les) (?:rendez-vous|consultations) """ +
            """(?:de|du) $NAMED_DAY|la giornata di $NAMED_DAY|""" +
            """(?:tutti gli appuntamenti|tutte le visite) di $NAMED_DAY)(?![\p{L}])""",
    )

private val FOR_NOW =
    foldedRegex(
        """until further notice|bis auf weiteres|jusqu'à nouvel (?:ordre|avis)|fino a nuov[oa] """ +
            """(?:avviso|comunicazione)""",
    )

private val ON_A_DAY = foldedRegex("""(?<![\p{L}])$NAMED_DAY(?![\p{L}]| \d)""")

private val CLOSED_THEN =
    foldedRegex(
        """(?<![\p{L}])(?:closed|(?:to|will|'ll) (?:shut|close)|geschlossen|(?:haben|bleibt|bleiben|ist|sind) """ +
            """(?:[^,.!?]{0,40}? )?zu(?= ?(?:[.,;!]|$))|""" +
            """fermée?s?|chius[oiae])(?![\p{L}])""",
    )

/** A sign-up or a record that closes, and not the sender's place: "registration is closed on 28 January". */
private val CLOSES_NO_PLACE =
    foldedRegex(
        """(?<![\p{L}])(?:registration|bookings?|applications?|enrol?lment|ticket|dossier|inscriptions?|""" +
            """iscrizion[ei]|\p{L}{0,12}anmeldung)""" +
            """(?: (?!(?:we|wir|nous)(?![\p{L}]))[\p{L}\d.'-]{1,14}){0,5}? """ +
            """(?:closed|close|shut|geschlossen|fermée?s?|chius[oiae])(?![\p{L}])""",
    )

/** Another place, a part of the day, or a day on which it is open after all. */
private val LEAVES_THE_PLACE_OPEN =
    foldedRegex(
        """(?<![\p{L}])(?:car park|parking|entrance|gate|road|street|lift|elevator|café|cafe|canteen|kitchen|pool|""" +
            """parkplatz|parkhaus|tiefgarage|zufahrt|\p{L}{0,8}eingang|\p{L}{0,12}strasse|\p{L}{0,8}lift|aufzug|""" +
            """cafeteria|kantine|küche|entrée|rue|route|ascenseur|cafétéria|cantine|piscine|""" +
            """parcheggio|ingresso|strada|ascensore|bar|mensa|piscina|""" +
            """not|nicht|pas|non|morning|afternoon|evening|vormittag|vormittags|nachmittag|nachmittags|abend|""" +
            """abends|matin|après-midi|soir|mattina|pomeriggio|(?:di|la|alla) sera|\d{1,2} ?(?:am|pm|uhr|""" +
            """h))(?![\p{L}])|""" +
            """(?<!\d)\d{1,2}[:.]\d{2}(?![.\d])""",
    )
