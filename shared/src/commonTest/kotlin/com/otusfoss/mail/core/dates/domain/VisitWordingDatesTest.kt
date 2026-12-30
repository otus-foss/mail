package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Wordings for a visit: somebody booked in, expected, entered in a diary or moved. */
class VisitWordingDatesTest {
    @Test
    fun somebodyBookedInOrABoilerServiceIsAVisit() =
        check(
            tuesday(
                "vet",
                "Bella is booked in for her annual booster on Wednesday 27 January 2027 at 4.15pm with Dr. Lind.",
                "Event 2027-01-27 16:15",
                subject = "Bella's appointment",
            ),
            tuesday(
                "boiler",
                "Your annual boiler service is booked for Monday 25 January 2027 between 8am and 1pm.",
                "Event 2027-01-25 08:00 300m",
                subject = "Your boiler service visit",
            ),
            tuesday("parcel", "Your parcel is booked in for delivery on 3 February 2027 at 10:00."),
        )

    @Test
    fun interviewsCoursesAndInspectionsAreNamedInManyWays() =
        check(
            tuesday(
                "writing to confirm",
                "I'm writing to confirm your interview on Wednesday, January 20, 2027 at 2:00 PM at our office.",
                "Event 2027-01-20 14:00",
            ),
            tuesday(
                "invited to a first talk",
                "Gerne laden wir Sie zu einem ersten Gespräch ein:\nMittwoch, 27. Januar 2027, 10.00 Uhr",
                "Event 2027-01-27 10:00",
            ),
            tuesday(
                "entered",
                "wir haben für Mogli folgenden Termin eingetragen: Mittwoch, 20.01.2027, 17:45 Uhr, Impfung.",
                "Event 2027-01-20 17:45",
            ),
            tuesday(
                "expecting the car",
                "Wir erwarten Ihr Fahrzeug am Dienstag, 2. Februar 2027 um 07:30 Uhr in unserer Garage.",
                "Event 2027-02-02 07:30",
            ),
            tuesday("course start", "Kursbeginn: Montag, 15.02.2027, 18:30 Uhr", "Event 2027-02-15 18:30"),
            tuesday("inspection", "Prüftermin: Mittwoch, 24.02.2027, 13:10 Uhr", "Event 2027-02-24 13:10"),
            tuesday("blood draw", "Blutentnahmetermin: 26.01.2027, 14:30 Uhr", "Event 2027-01-26 14:30"),
            tuesday("tyres", "Reifenwechseltermin: 26.01.2027, 14:30 Uhr", "Event 2027-01-26 14:30"),
            tuesday(
                "car hire",
                "Abholung: 19.02.2027, 09:00 Uhr, Flughafen Palma\nRückgabe: 22.02.2027, 18:00 Uhr",
                "Event 2027-02-19 09:00",
                subject = "Ihre Mietwagenbuchung 6620118",
            ),
        )

    @Test
    fun aMeetingToolThatNamesDevicesStillConfirms() =
        check(
            tuesday(
                "webinar",
                "Thank you for registering for Database Tuning Basics.\nDate & Time: Jan 28, 2027 11:00 AM\n" +
                    "Join from a PC, Mac, iPad, iPhone or Android device:",
                "Event 2027-01-28 11:00",
                subject = "Database Tuning Basics Confirmation",
            ),
            tuesday(
                "sign-in report",
                "New device signed in.\nWhen: Jan 28, 2027 11:00 AM",
                subject = "Your account event",
            ),
        )

    @Test
    fun theNewDayIsReadWithoutAWordForMoving() =
        check(
            tuesday(
                "rescheduled for",
                "Your appointment on 26 January 2027 has been rescheduled for 4 February 2027 at 9:00.",
                "Event 2027-02-04 09:00",
            ),
            tuesday(
                "takes place on",
                "Your lesson of 26 January 2027 now takes place on 4 February 2027 at 9:00.",
                "Event 2027-02-04 09:00",
            ),
            tuesday("payment moved", "The payment deadline for your booking has been moved to 4 February 2027."),
            tuesday("delivery moved", "Your delivery appointment has been rescheduled to 19 January 2027."),
            tuesday("needs a new day", "Your appointment is on 21 January 2027 and we need to find a new date for it."),
        )

    @Test
    fun whatTheReaderIsAskedNotToDoTakesNothingBack() =
        check(
            tuesday(
                "do not eat",
                "Your appointment is on 21 January 2027 at 10:40 and you should not eat for eight hours before it.",
                "Event 2027-01-21 10:40",
            ),
            tuesday(
                "nicht früher",
                "Ihr Termin ist am 21. Januar 2027 um 10:40 Uhr, bitte kommen Sie nicht früher als zehn Minuten.",
                "Event 2027-01-21 10:40",
            ),
            tuesday(
                "non-refundable",
                "Your stay is booked for Friday 12 February 2027 and is non-refundable.",
                "Event 2027-02-12",
            ),
            tuesday(
                "full service",
                "Your car is booked in for a full service on 3 February 2027 at 08:30.",
                "Event 2027-02-03 08:30",
            ),
        )
}
