package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Two signs together tell that a visit is off, one alone does not. */
class WeakSignsTest {
    @Test
    fun twoSignsTakeTheVisitBack() =
        visitTakenBack(
            "The hygienist is off sick. We'll contact you as soon as we have another slot.",
            "Really sorry, I double booked myself. Friday?",
            "Frau Keller ist krank. Wir suchen einen neuen Termin.",
            "Notre hygiéniste est en arrêt maladie. Nous vous proposerons une autre date.",
            "La dottoressa è malata. Le proporremo un'altra data.",
        )

    @Test
    fun oneSignLeavesIt() =
        visitStays(
            "Sorry, I can't find the form you sent.",
            "We will call you about the insurance.",
            "Dr Lee is off sick, so Dr Patel takes over.",
            "Would another day be better for the invoice?",
        )

    @Test
    fun signsOfSomethingElseDoNotAddUp() =
        visitStays(
            "Unfortunately the card machine is broken, please bring cash. We'll get back to you about the receipt.",
            "Leider ist das Kartenterminal defekt. Wir melden uns wegen der Quittung.",
            "Sorry about that. We'll write to you about the parking.",
        )

    @Test
    fun aSentenceThatKeepsTheVisitOutweighsThem() =
        visitStays(
            "Dr Lee is off sick, sorry. Dr Patel will see you. The time is the same.",
            "Sorry, Tom has the flu and can't do Thursday, so it's just us. Looking forward to it!",
        )
}
