package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val MOVED = "Event 2027-01-28"

/** A visit that moved gives its new day, also in a mail that says the old one is off. */
class MovedVisitDatesTest {
    @Test
    fun theNewDayIsNamed() =
        check(
            tuesday("rescheduled", "Your appointment has been rescheduled to 28 January 2027.", MOVED),
            tuesday("moved", "Your appointment was moved to 28 January 2027.", MOVED),
            tuesday("verschoben", "Ihr Termin wurde auf den 28. Januar 2027 verschoben.", MOVED),
            tuesday("verlegt", "Ihr Termin wird auf den 28.01.2027 verlegt.", MOVED),
            tuesday("nouveau", "Votre nouveau rendez-vous est le 28 janvier 2027.", MOVED),
            tuesday("reporté", "Votre rendez-vous est reporté au 28 janvier 2027.", MOVED),
            tuesday("nuovo", "Il nuovo appuntamento è il 28 gennaio 2027.", MOVED),
            tuesday("spostato", "Il tuo appuntamento è stato spostato al 28 gennaio 2027.", MOVED),
        )

    @Test
    fun fromOneDayToAnother() =
        check(
            tuesday("from", "We have moved your appointment from 22 January to 28 January.", MOVED),
            tuesday("vom", "Ihr Termin wurde vom 22. Januar auf den 28. Januar verschoben.", MOVED),
            tuesday("du", "Votre rendez-vous est reporté du 22 janvier au 28 janvier.", MOVED),
            tuesday("dal", "Il tuo appuntamento è spostato dal 22 gennaio al 28 gennaio.", MOVED),
        )

    @Test
    fun theOldDayDoesNotComeBack() =
        check(
            tuesday(
                "cancelled, then new",
                "Your appointment on 22 January was cancelled.\nYour new appointment is on 28 January 2027.",
                MOVED,
            ),
            tuesday(
                "rescheduled, then new",
                "Your appointment has been rescheduled.\nYour new appointment is on 28 January 2027 at 10:00.",
                "$MOVED 10:00",
                subject = "Appointment rescheduled",
            ),
        )

    @Test
    fun aMoveThatGivesNoDay() =
        check(
            tuesday("from a list", "Your appointment was moved to 28 January 2027.", fromList = true),
            tuesday("no day", "Your appointment was moved. Your new appointment still needs a date."),
            tuesday("in doubt", "Your appointment might be moved to 28 January 2027."),
            tuesday("asked", "Can your appointment be moved to 28 January 2027?"),
        )
}
