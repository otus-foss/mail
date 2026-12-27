package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A hire with both its ends timed starts at the pick-up. */
class HireDatesTest {
    private val van = table("Abholung|30.04.2027, 8:00 Uhr", "Rückgabe|01.05.2027, 18:00 Uhr")

    @Test
    fun thePickUpCountsAndTheReturnAddsNoDay() =
        check(
            mail("Ihre Reservierung", "Vielen Dank, Ihre Zahlung ist eingegangen.\n$van", "Event 2027-04-30 08:00"),
            mail(
                "Location confirmée",
                "Retrait : 9 août 2027 à 10h00\nRetour : 16 août 2027 à 10h00",
                "Event 2027-08-09 10:00",
            ),
            mail(
                "Costume hire",
                table("Collection|3 May 2027 16:00", "Return by|6 May 2027 12:00"),
                "Event 2027-05-03 16:00",
            ),
        )

    @Test
    fun aQuoteBooksNothingAndALoanIsDueBack() =
        check(
            mail("Unser Angebot", van),
            mail(
                "Vos prêts",
                "Bibliothèque de Lens.\nRetrait : 3 mai 2027 à 9h\nRetour avant le : 6 mai 2027",
                "Due 2027-05-06",
            ),
        )

    @Test
    fun aPaymentDueOnTheReturnDayStays() {
        val hire = "Collection\t3 May 2027 16:00\nReturn by\t6 May 2027 12:00"
        check(
            mail("Costume hire", "$hire\nPayment due: 6 May 2027", "Event 2027-05-03 16:00, Due 2027-05-06"),
            mail("Costume hire", "$hire\nDue date: 6 May 2027", "Event 2027-05-03 16:00, Due 2027-05-06"),
        )
    }
}
