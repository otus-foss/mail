package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A label alone in a cell heads the next cell, as a label with its colon does. */
class CellBorderDatesTest {
    private val day = "Event 2027-05-29 20:00"

    @Test
    fun aLabelThatNeedsAColonIsReadInACellOfItsOwn() =
        check(
            mail("Your concert", table("New date|Saturday 29 May 2027, 20:00"), day),
            mail("Dein Konzert", table("Neuer Termin|Samstag, 29. Mai 2027, 20:00 Uhr"), day),
            mail("Votre concert", table("Nouvelle date|samedi 29 mai 2027 à 20h"), day),
            mail("Il tuo concerto", table("Nuova data|sabato 29 maggio 2027 alle 20:00"), day),
        )

    @Test
    fun aCellOverItsValueReadsTheSame() =
        check(
            mail("Votre concert", table("Nouvelle date", "samedi 29 mai 2027 à 20h"), day),
            mail("Your concert", table("New date", "Saturday 29 May 2027, 20:00"), day),
        )

    @Test
    fun aCellThatSaysMoreThanALabelIsNone() =
        check(
            mail("Le mois au musée", table("Nouvelle date|de l'exposition sur le site, samedi 29 mai 2027")),
            mail("Your newsletter", table("Last updated|29 May 2027")),
            mail("Ihr Konto", table("Zuletzt geändert|29. Mai 2027")),
        )
}
