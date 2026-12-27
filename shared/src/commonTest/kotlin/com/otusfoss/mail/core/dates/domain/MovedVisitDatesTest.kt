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
    fun theSenderMovesItNow() =
        check(
            tuesday("moving", "We are moving your appointment to 28 January 2027.", MOVED),
            tuesday("verschieben", "Wir verschieben das Gespräch auf den 28. Januar 2027.", MOVED),
            tuesday("déplaçons", "Nous déplaçons votre rendez-vous au 28 janvier 2027.", MOVED),
            tuesday("spostiamo", "Spostiamo a giovedì 28 gennaio 2027.", MOVED),
            tuesday("instead", "I'll come on Thursday 28 January instead.", MOVED),
            tuesday("then more", "I'll come on Thursday 28 January instead and stay late if that suits.", MOVED),
        )

    @Test
    fun aLabelNamesTheNewDay() =
        check(
            tuesday(
                "was and is",
                "We have had to move your appointment.\nYour appointment was: Friday 22 January\n" +
                    "Your new appointment is: Thursday 28 January",
                MOVED,
            ),
            tuesday(
                "eingetragen",
                "Leider müssen wir den Termin am 22. Januar verschieben.\nNeu haben wir für Sie eingetragen:\n" +
                    "Donnerstag, 28. Januar",
                MOVED,
            ),
            tuesday("delivery", "Your parcel is late.\nNew delivery date: 28 January 2027"),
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

    @Test
    fun aNewDayThatWasCancelledSinceIsGone() =
        check(
            tuesday(
                "the day",
                "Your appointment was moved to 28 January 2027 at 10:00. " +
                    "The appointment on 28 January 2027 has since been cancelled.",
            ),
            tuesday(
                "another hour of it",
                "Your appointment was moved to 28 January 2027 at 14:00. " +
                    "The appointment on 28 January 2027 at 10:00 has been cancelled.",
                "$MOVED 14:00",
            ),
        )

    @Test
    fun whereItIsNowOutweighsWhereItWas() =
        check(
            mail(
                "Change to your appointment",
                "Your appointment was scheduled for Thursday 21 January 2027 at 10:30. " +
                    "It is now on Thursday 28 January 2027 at 9:00.",
                "$MOVED 09:00",
            ),
            tuesday(
                "was booked",
                "Your table was booked for Thursday 21 January and is now booked for Thursday 28 January 2027.",
                MOVED,
            ),
        )

    @Test
    fun aMovedDeliveryOrDeadlineNamesNoVisit() =
        check(
            tuesday("delivery", "New date: 28 January 2027", subject = "Delivery postponed"),
            tuesday("deadline", "New date: 28 January 2027", subject = "Payment deadline extended"),
            tuesday("a lesson", "New date: 28 January 2027", MOVED, subject = "Your lesson was postponed"),
        )

    @Test
    fun theNewHourCancelledSinceIsGone() =
        check(
            tuesday(
                "that hour of it",
                "Your appointment was moved to 28 January 2027 at 10:00. " +
                    "The appointment on 28 January 2027 at 10:00 has since been cancelled.",
            ),
        )
}
