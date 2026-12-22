package com.otusfoss.mail.core.dates.data

import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** The dates in the minutes of a meeting are what others have to do. */
class MinutesDatesTest {
    private val reader = MailDateReader(zone = { TimeZone.of("Europe/Zurich") })

    private fun dates(
        subject: String,
        body: String = "Hi all,\n\nThe venue deposit is due on 28 February 2027.",
    ) = reader.read(dateMail(plain = body, subject = subject)).dates.size

    @Test
    fun aSubjectThatNamesMinutesGivesNoDueDate() {
        listOf(
            "Minutes of the board meeting",
            "Re: Minutes of the board meeting",
            "Meeting notes",
            "Notes from Tuesday",
            "Protokoll Vorstandssitzung",
            "Sitzungsprotokoll",
            "Compte rendu de la réunion",
            "Procès-verbal",
            "Verbale della riunione",
        ).forEach { assertEquals(0, dates(it), it) }
    }

    @Test
    fun aHeadingThatNamesMinutesGivesNone() {
        assertEquals(0, dates("Tuesday", "Meeting notes\n\nThe venue deposit is due on 28 February 2027."))
    }

    @Test
    fun otherMinutesAreNoRecord() {
        listOf(
            "Pay in 5 minutes",
            "10 minutes left",
            "Verbale di contestazione",
            "Your bill",
        ).forEach { assertEquals(1, dates(it), it) }
    }

    @Test
    fun aRecapIsMinutesOnlyOfAMeeting() {
        listOf(
            "Recap of our meeting",
            "Zusammenfassung der Sitzung",
            "Récapitulatif de la réunion",
            "Riepilogo della riunione",
        ).forEach { assertEquals(0, dates(it), it) }
        listOf("Zusammenfassung Ihrer Bestellung", "Recap of your order").forEach { assertEquals(1, dates(it), it) }
    }
}
