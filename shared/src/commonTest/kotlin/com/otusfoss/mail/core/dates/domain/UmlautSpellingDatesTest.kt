package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** A sender who types "ae", "oe" and "ue" for an umlaut is read the same way. */
class UmlautSpellingDatesTest {
    private fun spellings(
        text: String,
        expected: String = "",
    ): List<DateCase> {
        val typed =
            text
                .replace("ä", "ae")
                .replace("ö", "oe")
                .replace("ü", "ue")
                .replace("Ü", "Ue")
        return listOf(DateCase("umlauts: $text", text, expected), DateCase("typed: $typed", typed, expected))
    }

    @Test
    fun aBillsDay() =
        check(
            *spellings("Fällig am: 29.01.2027", DUE).toTypedArray(),
            *spellings("Bitte überweisen Sie CHF 84.10 bis zum 29.01.2027.", DUE).toTypedArray(),
            *spellings("Es ist keine weitere Zahlung nötig.\nFällig am: 29.01.2027").toTypedArray(),
        )

    @Test
    fun aVisit() =
        check(
            *spellings("Ihr Termin am 29.01.2027 um 14:30 Uhr ist bestätigt.", "Event 2027-01-29 14:30").toTypedArray(),
            *spellings(
                "Vielen Dank für Ihre Anfrage. Sie können die Wohnung am Freitag, 29. Januar um 11 Uhr besichtigen.",
                "Event 2027-01-29 11:00",
            ).toTypedArray(),
            *spellings("Ihr Vorstellungsgespräch ist am 29.01.2027 um 10:00 Uhr.", "Event 2027-01-29 10:00")
                .toTypedArray(),
        )

    @Test
    fun accentsSentAsCharactersOfTheirOwn() =
        check(
            tuesday("German", "Zahlbar bis 15. Ma\u0308rz 2027.", "Due 2027-03-15"),
            tuesday("French", "Due date: 15 fe\u0301vrier 2027", "Due 2027-02-15"),
            tuesday(
                "midday",
                "Alors on se retrouve le vendredi 29 janvier à midi devant la porte.",
                "Event 2027-01-29",
            ),
        )

    @Test
    fun aRenewal() =
        check(
            *spellings("Ihr Abonnement verlängert sich am 29.01.2027.", "Renewal 2027-01-29").toTypedArray(),
        )

    @Test
    fun aBookLentAndItsDay() =
        check(
            *spellings("Ihre Ausleihe aus der Bücherei\nRückgabe bis: 29.01.2027", DUE).toTypedArray(),
        )
}
