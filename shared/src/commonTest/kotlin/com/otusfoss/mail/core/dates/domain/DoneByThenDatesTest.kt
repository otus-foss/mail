package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** "Bis" is "until" as well as "by": only what is done once is due on its day. */
class DoneByThenDatesTest {
    @Test
    fun whatGoesOnUntilADayIsNotDueOnIt() =
        check(
            tuesday("patience", "Wir bitten Sie um Geduld bis zum 29. Januar 2027."),
            tuesday("entrance", "Bitte benutzen Sie bis zum 29. Januar 2027 den Hintereingang."),
            tuesday("windows", "Bitte lassen Sie die Fenster bis zum 29. Januar 2027 geschlossen."),
            tuesday("receipt", "Bitte bewahren Sie die Zahlungsbestätigung bis zum 29. Januar 2027 auf."),
            tuesday("reason", "Bitte halten Sie den Hof bis zum 29. Januar 2027 frei, damit wir liefern können."),
        )

    @Test
    fun whatIsDoneOnceIsDue() =
        check(
            tuesday("slip", "Bitte verwenden Sie für die Zahlung bis zum 29. Januar 2027 den Einzahlungsschein.", DUE),
            tuesday("parted", "Bitte bringen Sie die Bücher bis Freitag, 29. Januar 2027, wieder mit.", DUE),
            tuesday("noun", "Wir bitten um Zusendung des Zählerstands bis 29. Januar 2027.", DUE),
            tuesday("latest", "Bitte räumen Sie den Spint bis spätestens 29. Januar 2027.", DUE),
        )
}
