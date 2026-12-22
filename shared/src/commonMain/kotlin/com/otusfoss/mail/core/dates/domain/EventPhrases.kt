package com.otusfoss.mail.core.dates.domain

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

/** Labels of where a visit went. */
private val NEW_DATES =
    overlappingWords(
        listOf("new date", "new time", "new date and time", "new appointment", "neuer termin", "neues datum") +
            listOf("nouvelle date", "nouveau rendez-vous", "nuova data", "nuovo appuntamento"),
    )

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
    Regex(
        """(?<![\p{L}])(?:appointment|booking|reservation|termin|buchung|reservierung|reservation|rendez-vous|""" +
            """appuntamento|prenotazione)(?![\p{L}])[^.!?:]{0,40}(?<![\p{L}])(?:confirmed|booked|gebucht|""" +
            """bestatigt|reserviert|confirmee?|reservee?|confermat[oa]|prenotat[oa]) ?: ?$""",
    )

private val SAYS_NEW = wholeWords(listOf("new", "neue[rsn]?", "nouveau", "nouvelle", "nuov[oa]"))

/** The phrases on this line that an appointment's or a booking's day may follow. */
internal fun DateLine.eventCues(): List<Cue> =
    bookingCues() +
        travelCues() +
        invitationCues() +
        cues(DateKind.Event, DATE_LABELS) +
        places(NEW_DATES).filter { hasColonAfter(it) }.map { Cue(DateKind.Event, it, anew = true) } +
        places(WHEN).filter { hasColonAfter(it) && isLabel(it) }.map { Cue(DateKind.Event, it, Need.Moment) } +
        places(WITH_COLON).filter { hasColonAfter(it) && opensPlainly(it) }.map { appointmentCue(it) } +
        places(CELLS).filter(::isCell).map { Cue(DateKind.Event, it) }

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
