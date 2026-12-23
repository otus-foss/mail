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
                "good news that have upcoming about kind you've we've booked scheduled an our i i'm writing " +
                "wanted that remind you",
        determiners = "your the our a an",
        kinds =
            "next upcoming new dental dentist's medical doctor's eye vet hospital hair haircut massage physio " +
                "physiotherapy therapy service online video phone annual yearly",
        nouns =
            listOf("appointment", "booking", "reservation", "table", "visit", "consultation", "check-?up", "flight") +
                listOf("trip", "stay", "interview", "viewing", "inspection", "class", "course", "lesson") +
                listOf("haircut", "eye test", "session", "call", "fitting", "car service", "service visit") +
                listOf("(?:boiler|heating|gas) service(?: visit)?", "examination", "screening", "scan") +
                listOf("you(?: have|'ve got) (?:an? |your )?(?:\\p{L}{1,14} )?(?:appointment|booking|reservation)") +
                listOf("you(?:'re| are) booked(?: in)?", "we(?:'ve| have) booked your (?:service|mot)") +
                listOf("booked in for (?:its |an? |your )?(?:(?:full|annual|interim) )?(?:mot|service)") +
                listOf(
                    "(?:engineer|technician|installer|plumber|electrician) will (?:visit|come|call(?! the))(?: you)?",
                ),
        middle =
            "is has been was are confirmed booked scheduled reserved set on for at in with the a an your our new " +
                "now clinic surgery practice office salon studio restaurant approaching coming up soon",
        prepositions = "with at in for",
    )

private val GERMAN =
    VisitLanguage(
        greetings = "guten hallo liebe lieber liebes sehr gruezi hoi sali salu servus moin",
        opening =
            "hiermit bestätigen wir ihnen dir gerne gern erinnern sie an dich erinnerung freuen uns auf vielen " +
                "dank für das ist eine ihren ihre hinweis kurzer zum zu einem laden du haben ich bestätige erinnere",
        determiners = "ihr ihre ihren ihrem ihrer dein deine deinen deinem unser unsere unseren der die das den ein",
        kinds = "neuer neue neuen nächster nächste nächsten kommender kommende kommenden jährliche jährlichen",
        nouns =
            listOf(TERMIN, PICK_UP_TERMIN, GERMAN_BOOKING, "reservation", "vorstellungsgespräch") +
                listOf(
                    "besuch",
                    "flug",
                    "reise",
                    "aufenthalt",
                    "behandlung",
                    "sitzung",
                    "kurs",
                    "terminbestätigung",
                    "führung",
                    "untersuchung",
                    "(?:wohnungs)?besichtigung",
                    "beratung(?:sgespräch)?",
                    "besprechung",
                    "(?:heizungs|jahres)(?:wartung|service)",
                ) +
                listOf("(?:sie haben|du hast|ihr habt) (?:einen |ein )?(?:\\p{L}{1,20} )?termin") +
                listOf("techniker(?:in)? (?:besucht|kommt)(?: sie| dich| bei ihnen)?"),
        middle =
            "ist wurde bestätigt gebucht reserviert am um für im in bei mit vom an auf der die das den dem ihre " +
                "ihren neu neuen uns findet statt fest fix steht bevor bald",
        prepositions = "bei mit in im für",
    )

private val FRENCH =
    VisitLanguage(
        greetings = "bonjour bonsoir madame monsieur cher chère",
        opening =
            "nous vous confirmons rappelons rappel de votre avons le plaisir confirmer que je j'ai " +
                "écris pour confirme rappelle",
        determiners = "votre vos ton ta la le l' un une notre nos",
        kinds = "prochain prochaine nouveau nouvelle annuel annuelle",
        nouns =
            listOf("rendez-vous", "réservation", "consultation", "visite", "vol", "séjour", "séance", "cours") +
                listOf("examen", "entretien", "(?:vous avez|tu as) (?:un )?(?:\\p{L}{1,14} )?rendez-vous") +
                listOf("technicien(?:ne)? (?:passera|viendra)(?: chez vous| chez toi)?"),
        middle =
            "est a été confirmé confirmée prévu prévue fixé fixée réservé réservée le la les du au à pour chez " +
                "avec dans votre de contrôle cabinet aura lieu docteur approche bientôt chaudière technique",
        prepositions = "chez avec à pour dans au",
    )

private val ITALIAN =
    VisitLanguage(
        greetings = "gentile buongiorno buonasera ciao salve",
        opening =
            "le ti vi la confermiamo ricordiamo promemoria siamo lieti di confermare che scrivo per " +
                "confermo ricordo",
        determiners = "il la l' tuo suo tua sua vostro vostra un una nostro nostra",
        kinds = "prossimo prossima nuovo nuova annuale",
        nouns =
            listOf("appuntamento", "prenotazione", "visita", "volo", "soggiorno", "seduta", "lezione", "corso") +
                listOf(
                    "colloquio",
                    "manutenzione",
                    "esame",
                    "revisione",
                    "tavolo",
                    "(?:ha|hai|avete) un (?:\\p{L}{1,14} )?appuntamento",
                ) +
                listOf("tecnico (?:passera|verra)(?: da (?:te|lei|voi))?"),
        middle =
            "è stato stata confermato confermata fissato fissata prenotato prenotata il del per da con presso in " +
                "al alle ore la lo di un una controllo tavolo giorno studio ambulatorio si avvicina presto " +
                "della caldaia",
        prepositions = "con presso da in per",
    )

private val LANGUAGES = listOf(ENGLISH, GERMAN, FRENCH, ITALIAN)

private fun words(of: (VisitLanguage) -> String): Set<String> = LANGUAGES.flatMap { of(it).folded().split(' ') }.toSet()

internal val GREETINGS = words { it.greetings }
internal val OPENING_WORDS = words { it.opening } + words { it.determiners } + words { it.kinds }
internal val MIDDLE_WORDS = words { it.middle }
internal val NAME_LEADS = words { it.prepositions }
internal val ARTICLES =
    setOf("the", "der", "die", "das", "den", "dem", "la", "le", "les", "il", "l'", "your", "our") +
        setOf("unserem", "unserer", "ihrem", "ihrer", "notre", "nos", "nostro", "nostra")
internal val TITLES =
    setOf("dr", "drs", "prof", "med", "mr", "mrs", "ms", "herr", "herrn", "frau", "mme", "docteur") +
        setOf("dott", "dott.ssa", "dr.ssa", "sig", "sig.ra")
internal val PEOPLE_WORDS =
    setOf("people", "persons", "guests", "personen", "gaste", "gaeste", "personnes", "couverts", "persone")

internal val BOOKING_NOUNS = LANGUAGES.flatMap { it.nouns }

/** What may stand after a preposition without being a name: "for a dental check-up". */
internal val KIND_WORDS = words { it.determiners } + words { it.kinds }
