package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.foldedRegex
import com.otusfoss.mail.core.text.overlappingWords
import com.otusfoss.mail.core.text.wholeWords

/** Labels that name a visit's day, whose value follows. */
private val DATE_LABELS =
    overlappingWords(
        listOf("appointment date", "appointment time", "reservation date", "travel date", "date of travel") +
            listOf("event date", "reisedatum", "reisetermin", "veranstaltungsdatum", "date du rendez-vous") +
            listOf("date de voyage", "date du voyage", "data dell'appuntamento", "data del viaggio") +
            listOf("visit date", "date of visit", "besuchsdatum", "date de la visite", "data della visita"),
    )

/** Labels of where a course starts, with a colon: "Start date" alone would be a job's or a contract's. */
private val COURSE_STARTS =
    overlappingWords(
        listOf("course starts", "course start date", "class starts", "kursbeginn", "kursstart", "beginn des kurses") +
            listOf("début du cours", "début des cours", "inizio corso", "inizio del corso"),
    )

/** "wir haben folgenden Termin eingetragen:", "nous avons noté le rendez-vous suivant :" before the day. */
private val ENTERED =
    Regex(
        """(?<![\p{L}])(?:(?:\p{L}{0,14}termin|appointment)(?: \p{L}{1,12}){0,3} """ +
            """(?:eingetragen|vorgemerkt|reserviert|notiert|eingeplant|booked|entered|noted|scheduled)|""" +
            """(?:note|reserve|fixe|enregistre|segnato|fissato|prenotato|registrato)(?: \p{L}{1,12}){0,3} """ +
            """(?:rendez-vous suivant|appuntamento seguente|seguente appuntamento)) ?: ?""",
    )

/** Labels of where a visit went. */
private val NEW_DATES =
    overlappingWords(
        listOf("new date", "new time", "new date and time", "new appointment", "neuer termin", "neues datum") +
            listOf("nouvelle date", "nouveau rendez-vous", "nuova data", "nuovo appuntamento"),
    )

/** A trip's new time of leaving. A colleague leaves and new stock comes on a day alone. */
private val NEW_DEPARTURES =
    overlappingWords(
        listOf("new departure", "neue abfahrt", "neuer abflug", "nouveau départ", "nuova partenza") +
            listOf("your new train", "your new flight", "ihr neuer zug", "ihr neuer flug") +
            listOf("votre nouveau train", "votre nouveau vol", "il tuo nuovo treno", "il tuo nuovo volo"),
    )

private val A_TIME =
    Regex("""[,|]? (?:at |um |a |alle )?\d{1,2}(?:[:.h]\d\d| ?uhr(?![\p{L}])|h(?![\p{L}])| ?[ap]\.?m(?![\p{L}]))""")

private val WHEN_WORDS =
    listOf("when", "date and time", "date & time", "wann", "datum und uhrzeit", "quand", "date et heure") +
        listOf("quando", "data e ora")
private val WHEN = overlappingWords(WHEN_WORDS)

private val WITH_COLON = overlappingWords(listOf("appointment", TERMIN, "rendez-vous", "appuntamento"))

/** What a table's cell may say before a date, without a colon. */
private val CELLS =
    overlappingWords(
        listOf("appointment", "your appointment", "termin", "ihr termin", "rendez-vous", "appuntamento"),
    )

/** A line of its own that heads the date under it. */
private val HEADINGS =
    setOf("termin", "ihr termin", "appointment", "your appointment", "rendez-vous", "votre rendez-vous") +
        setOf("appuntamento")

/** "Dein Termin ist gebucht:" heads the date under it. */
private val BOOKED_FOR =
    foldedRegex(
        """(?<![\p{L}])(?:appointment|booking|reservation|termin|buchung|reservierung|reservation|rendez-vous|""" +
            """appuntamento|prenotazione)(?![\p{L}])[^.!?:]{0,40}(?<![\p{L}])(?:confirmed|booked|gebucht|""" +
            """bestätigt|reserviert|confirmee?|reservee?|confermat[oa]|prenotat[oa]) ?: ?$""",
    )

private val SAYS_NEW = wholeWords(listOf("new", "neue[rsn]?", "nouveau", "nouvelle", "nuov[oa]"))

/** "Nous vous attendons le …": the reader is awaited on that day. */
internal val WELCOMES =
    listOf("look(?:ing)? forward to welcoming you", "nous (?:vous attendons|vous attendrons)(?! nombreux)") +
        listOf("(?:la|vi|ti) aspettiamo(?! numerosi)", "wir erwarten (?:sie|dich|euch)")

private val AWAITED = overlappingWords(WELCOMES)

/** In a mail that confirms a booking, a welcome to no crowd gives its day. */
internal fun DateLine.awaitedCues(context: SourceContext): List<Cue> =
    if (!context.words.confirmed) {
        emptyList()
    } else {
        cues(DateKind.Event, AWAITED).filterNot { FOR_ANYONE.containsMatchIn(folded.substring(sentence(it.range))) }
    }

/** The phrases on this line that an appointment's or a booking's day may follow. */
internal fun DateLine.eventCues(): List<Cue> =
    bookingCues() +
        travelCues() +
        cues(DateKind.Event, DATE_LABELS) +
        places(COURSE_STARTS).filter { hasColonAfter(it) && isLabel(it) }.map { Cue(DateKind.Event, it) } +
        enteredCues() +
        places(NEW_DATES).filter { hasColonAfter(it) }.map { Cue(DateKind.Event, it, anew = true) } +
        places(NEW_DEPARTURES)
            .filter { hasColonAfter(it) }
            .map { Cue(DateKind.Event, it, follows = A_TIME, anew = true) } +
        places(WHEN)
            .filter { isCell(it) || (hasColonAfter(it) && isLabel(it)) }
            .map { Cue(DateKind.Event, it, Need.Moment) } +
        places(WITH_COLON).filter { hasColonAfter(it) && opensPlainly(it) }.map { appointmentCue(it) } +
        places(CELLS).filter(::isCell).map { Cue(DateKind.Event, it) }

private fun DateLine.enteredCues(): List<Cue> =
    ENTERED
        .findAll(folded)
        .filter { nothingIsOff(folded.substring(0, it.range.last)) }
        .map { Cue(DateKind.Event, it.range.first..it.range.first + it.value.trimEnd(' ', ':').length - 1) }
        .toList()

private fun DateLine.confirmsBelow(): Boolean = BOOKED_FOR.containsMatchIn(folded) && nothingIsOff(folded)

private fun DateLine.appointmentCue(range: IntRange): Cue =
    Cue(DateKind.Event, range, anew = SAYS_NEW.containsMatchIn(folded.substring(0, range.first)))

/** The cue of this line when all it says is a heading for the date under it. */
internal fun DateLine.headingCues(): List<Cue> {
    val said = folded.trim(' ', ':')
    val from = folded.indexOf(said)
    val range = from until from + said.length
    return listOfNotNull(
        travelHeading(said, range)
            ?: Cue(DateKind.Event, range).takeIf { said in HEADINGS || confirmsBelow() }
            ?: Cue(DateKind.Event, range, Need.Moment).takeIf { said in WHEN_WORDS },
    )
}
