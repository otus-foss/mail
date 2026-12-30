package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val FOURTH = "Event 2027-02-04"

/** "When:" alone says when anything happens, so these mails name the visit. */
private const val VISIT = "Your booking"

/** Labels, reminders and lone dates that large senders print for a visit. */
class EventLabelDatesTest {
    @Test
    fun whenAndItsLikes() =
        check(
            tuesday("When", "When: Thursday, February 4, 2027 at 6:30 PM", "$FOURTH 18:30", subject = VISIT),
            tuesday("Date and time", "Date and time: 4 February 2027, 18:30", "$FOURTH 18:30", subject = VISIT),
            tuesday("Wann", "Wann: Donnerstag, 4. Februar 2027, 18:30 Uhr", "$FOURTH 18:30", subject = VISIT),
            tuesday("Datum und Uhrzeit", "Datum und Uhrzeit: 04.02.2027, 18:30 Uhr", "$FOURTH 18:30", subject = VISIT),
            tuesday("Quand", "Quand : jeudi 4 février 2027 à 18h30", "$FOURTH 18:30", subject = VISIT),
            tuesday("Date et heure", "Date et heure : 4 février 2027 à 18h30", "$FOURTH 18:30", subject = VISIT),
            tuesday("Quando", "Quando: giovedì 4 febbraio 2027 alle 18:30", "$FOURTH 18:30", subject = VISIT),
            tuesday("Data e ora", "Data e ora: 4 febbraio 2027, 18:30", "$FOURTH 18:30", subject = VISIT),
        )

    @Test
    fun whenSomethingHappened() =
        check(
            tuesday("sign-in", "We noticed a new sign-in.\nWhen: 13 January 2027, 10:00"),
            tuesday("payment", "You made a payment.\nWhen: 13 January 2027, 10:00"),
            tuesday("the arrival day", "When: 12 January 2027, 18:00"),
        )

    @Test
    fun reminders() =
        check(
            tuesday("that you have", "This is a reminder that you have an appointment on 4 February 2027.", FOURTH),
            tuesday("upcoming", "You have an upcoming appointment on 4 February 2027.", FOURTH),
            tuesday("about", "A reminder about your appointment on 4 February 2027.", FOURTH),
            tuesday("Hinweis", "Ein Hinweis auf Ihren Termin am 4. Februar 2027.", FOURTH),
        )

    @Test
    fun aDateUnderAShowsName() =
        check(
            tuesday(
                "tickets",
                "Paper Lanterns, the tour\nSamstag, 20. März 2027, 20:00 Uhr",
                "Event 2027-03-20 20:00",
                subject = "Deine Tickets",
            ),
            tuesday("no tickets", "Paper Lanterns, the tour\nSaturday 20 March 2027, 20:00", subject = "News"),
        )

    @Test
    fun travelLabels() =
        check(
            tuesday("Abflug", "Ihr Flug\nAbflug: 04.02.2027, 06:55", "$FOURTH 06:55"),
            tuesday("Hinfahrt", "Ihre Bahnreise\nHinfahrt: 04.02.2027, 08:32", "$FOURTH 08:32"),
            tuesday("Aller", "Votre train\nAller : 4 février 2027 à 08:58", "$FOURTH 08:58"),
            tuesday("Andata", "Il tuo treno\nAndata: 4 febbraio 2027, 09:12", "$FOURTH 09:12"),
            tuesday("Outbound", "Your flight\nOutbound: 4 February 2027, 09:12", "$FOURTH 09:12"),
            tuesday("rental pick-up", "Your rental car\nPick-up: 4 February 2027, 10:00", "$FOURTH 10:00"),
            tuesday("heading", "Your flight\nDeparting\n4 February 2027 09:12 Gatwick", "$FOURTH 09:12"),
            tuesday("return", "Your flight\nReturn: 4 February 2027, 10:00"),
        )

    @Test
    fun someoneComingBy() =
        check(
            tuesday("engineer", "Our engineer will visit on 4 February 2027.", FOURTH),
            tuesday("Techniker", "Der Techniker besucht Sie am 4. Februar 2027.", FOURTH),
            tuesday("technicien", "Notre technicien passera chez vous le 4 février 2027.", FOURTH),
            tuesday("tecnico", "Il nostro tecnico passerà da te il 4 febbraio 2027.", FOURTH),
            tuesday("parcel", "Your parcel driver will visit on 4 February 2027."),
        )

    @Test
    fun servicesAndInterviews() =
        check(
            tuesday("MOT", "Your vehicle AB12 CDE is booked in for its MOT on 4 February 2027.", FOURTH),
            tuesday("booked for", "We've booked an appointment for Sam on 4 February 2027.", FOURTH),
            tuesday("Vorstellung", "Wir laden dich zum Vorstellungsgespräch am 4. Februar 2027 ein.", FOURTH),
            tuesday("entretien", "Votre entretien aura lieu le 4 février 2027.", FOURTH),
            tuesday("colloquio", "Il tuo colloquio è il 4 febbraio 2027.", FOURTH),
            tuesday("dott.ssa", "Hai un appuntamento con la dott.ssa Neri il 4 febbraio 2027.", FOURTH),
        )

    @Test
    fun anItalianSeatUnderADayMakesItAShow() =
        check(mail("La Traviata", "La Traviata\n29 gennaio 2027, 20:00\nPosto 12", "Event 2027-01-29 20:00"))
}
