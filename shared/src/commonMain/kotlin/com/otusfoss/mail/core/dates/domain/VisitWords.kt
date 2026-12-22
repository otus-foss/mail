package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.folded

/**
 * The words one language's sentence about a visit may hold. Whatever stands on no list here gives no
 * date: a missing date is a small loss and a wrong one costs trust.
 */
private class VisitLanguage(
    /** What opens a greeting, which does not count before its comma. */
    val greetings: String,
    /** Words of confirming and reminding, which may stand before the booking. */
    val opening: String,
    /** "your", "Ihr", before the booking. */
    val determiners: String,
    /** Words for the kind of visit, which may stand in the booking. */
    val kinds: String,
    /**
     * What was booked, and whole ways of saying that the reader has a booking. A noun is a pattern,
     * so compounds such as "Zahnarzttermin" count.
     */
    val nouns: List<String>,
    /** Small words between the booking and its date, and the few that name a place or a kind. */
    val middle: String,
    /** After one of these a name may stand: "with Dr Hill", "bei Muster". */
    val prepositions: String,
)

private val ENGLISH =
    VisitLanguage(
        greetings = "dear hello hi hey",
        opening =
            "we we're are am is this a an the reminder of confirm confirms confirming confirmation pleased happy " +
                "delighted to just friendly quick look looking forward seeing you thank thanks for reminding your " +
                "good news",
        determiners = "your the our a an",
        kinds =
            "next upcoming new dental dentist's medical doctor's eye vet hospital hair haircut massage physio " +
                "physiotherapy therapy service online video phone",
        nouns =
            listOf("appointment", "booking", "reservation", "table", "visit", "consultation", "check-?up", "flight") +
                listOf("trip", "stay", "interview", "viewing", "inspection", "class", "course", "lesson") +
                listOf("you have an appointment", "you have a booking", "you have a reservation") +
                listOf("you've got an appointment", "you(?:'re| are) booked(?: in)?", "car service") +
                listOf("we(?:'ve| have) booked your (?:service|mot)"),
        middle =
            "is has been was are confirmed booked scheduled reserved set on for at in with the a an your our new " +
                "now clinic surgery practice office salon studio restaurant",
        prepositions = "with at in for",
    )

/** "Termin" also ends words for a deadline or a delivery, which are no visit. */
internal const val NOT_A_VISIT =
    "(?!abgabe|zahlungs|abrechnungs|liefer|kuendigungs|kundigungs|falligkeits|faelligkeits|einsende|versand)"

private val GERMAN =
    VisitLanguage(
        greetings = "guten hallo liebe lieber liebes sehr gruezi",
        opening =
            "hiermit bestätigen wir ihnen dir gerne gern erinnern sie an dich erinnerung freuen uns auf vielen " +
                "dank für das ist eine ihren ihre",
        determiners = "ihr ihre ihren ihrem ihrer dein deine deinen deinem unser unsere unseren der die das den ein",
        kinds = "neuer neue neuen nächster nächste nächsten kommender kommende kommenden",
        nouns =
            listOf("$NOT_A_VISIT\\p{L}{0,20}termin", "\\p{L}{0,20}reservierung", "reservation") +
                listOf("\\p{L}{0,20}buchung", "besuch", "flug", "reise", "aufenthalt", "behandlung", "sitzung") +
                listOf("kurs", "terminbestätigung", "sie haben einen termin", "du hast einen termin"),
        middle =
            "ist wurde bestätigt gebucht reserviert am um für im in bei mit vom an auf der die das den dem ihre " +
                "ihren neu neuen",
        prepositions = "bei mit in im für",
    )

private val FRENCH =
    VisitLanguage(
        greetings = "bonjour bonsoir madame monsieur cher chère",
        opening = "nous vous confirmons rappelons rappel de votre avons le plaisir confirmer",
        determiners = "votre vos ton ta la le l' un une",
        kinds = "prochain prochaine nouveau nouvelle",
        nouns =
            listOf("rendez-vous", "réservation", "consultation", "visite", "vol", "séjour", "séance", "cours") +
                listOf("vous avez rendez-vous", "vous avez un rendez-vous"),
        middle =
            "est a été confirmé confirmée prévu prévue fixé fixée réservé réservée le la les du au à pour chez " +
                "avec dans votre de contrôle cabinet",
        prepositions = "chez avec à pour dans au",
    )

private val ITALIAN =
    VisitLanguage(
        greetings = "gentile buongiorno buonasera ciao salve",
        opening = "le ti vi la confermiamo ricordiamo promemoria siamo lieti di confermare",
        determiners = "il la l' tuo suo tua sua vostro vostra un una",
        kinds = "prossimo prossima nuovo nuova",
        nouns =
            listOf("appuntamento", "prenotazione", "visita", "volo", "soggiorno", "seduta", "lezione", "corso") +
                listOf("ha un appuntamento", "hai un appuntamento", "avete un appuntamento"),
        middle =
            "è stato stata confermato confermata fissato fissata prenotato prenotata il del per da con presso in " +
                "al alle ore la lo di un una controllo tavolo giorno studio ambulatorio",
        prepositions = "con presso da in per",
    )

private val LANGUAGES = listOf(ENGLISH, GERMAN, FRENCH, ITALIAN)

private fun words(of: (VisitLanguage) -> String): Set<String> = LANGUAGES.flatMap { of(it).folded().split(' ') }.toSet()

internal val GREETINGS = words { it.greetings }
internal val OPENING_WORDS = words { it.opening } + words { it.determiners } + words { it.kinds }
internal val MIDDLE_WORDS = words { it.middle }
internal val NAME_LEADS = words { it.prepositions }
internal val ARTICLES = setOf("the", "der", "die", "das", "den", "dem", "la", "le", "les", "il", "l'", "your")
internal val TITLES = setOf("dr", "prof", "med", "mr", "mrs", "ms", "herr", "herrn", "frau", "mme", "dott", "sig")
internal val PEOPLE_WORDS =
    setOf("people", "persons", "guests", "personen", "gaste", "personnes", "couverts", "persone")

internal val BOOKING_NOUNS = LANGUAGES.flatMap { it.nouns }
internal val DETERMINERS = words { it.determiners }
internal val KIND_WORDS = words { it.kinds }
