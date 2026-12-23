package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DAY = "Event 2027-01-29"

/** A German compound is a visit's only when its first part is one of a visit. */
class CompoundVisitDatesTest {
    @Test
    fun aParcelsOrABanksDay() =
        check(
            tuesday("Zustelltermin", "Ihr Zustelltermin ist am 29.01.2027."),
            tuesday("Auslieferungstermin", "Ihr Auslieferungstermin ist am 29.01.2027."),
            tuesday("Liefertermin", "Ihr Liefertermin ist am 29.01.2027."),
            tuesday("Erscheinungstermin", "Ihr Erscheinungstermin ist am 29.01.2027."),
            tuesday("Fertigstellungstermin", "Ihr Fertigstellungstermin ist am 29.01.2027."),
            tuesday("Zinstermin", "Ihr Zinstermin ist am 29.01.2027."),
            tuesday("Wunschtermin", "Ihr Wunschtermin ist am 29.01.2027."),
            tuesday("Starttermin", "Ihr Starttermin ist am 29.01.2027."),
            tuesday("Abbuchung", "Die Abbuchung am 29.01.2027 erfolgt von Ihrem Konto."),
            tuesday("parcel pick-up", "Ihr Abholtermin ist am 29.01.2027."),
        )

    @Test
    fun aVisitsOwnDay() =
        check(
            tuesday("Arzttermin", "Ihr Arzttermin ist am 29.01.2027.", DAY),
            tuesday("Zahnarzttermin", "Ihr Zahnarzttermin ist am 29.01.2027.", DAY),
            tuesday("Behandlungstermin", "Ihr Behandlungstermin ist am 29.01.2027.", DAY),
            tuesday("Servicetermin", "Ihr Servicetermin ist am 29.01.2027.", DAY),
            tuesday("Werkstatttermin", "Ihr Werkstatttermin ist am 29.01.2027.", DAY),
            tuesday("Besichtigungstermin", "Ihr Besichtigungstermin ist am 29.01.2027.", DAY),
            tuesday("Hotelbuchung", "Ihre Hotelbuchung für den 29.01.2027 ist bestätigt.", DAY),
            tuesday("Tischbuchung", "Ihre Tischbuchung für den 29.01.2027 ist bestätigt.", DAY),
            tuesday("car pick-up", "Ihr Abholtermin für das Fahrzeug ist am 29.01.2027.", DAY),
        )

    @Test
    fun theDayBeforeTheWordFollowsTheSameRule() =
        check(
            mail("Versand", "Sie haben am 29.01.2027 einen Zustelltermin."),
            mail("Versand", "Am 29.01.2027 haben Sie einen Zustelltermin."),
            mail("Praxis", "Sie haben am 29.01.2027 einen Augenarzttermin.", DAY),
        )
}
