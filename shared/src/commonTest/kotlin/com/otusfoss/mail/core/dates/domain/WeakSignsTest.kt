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
            "I'm off sick today. I'll call you next week.",
        )

    @Test
    fun aCallNextWeekIsNoTalkOfAnotherDay() =
        visitStays(
            "Thanks! I'll call you next week.",
            "I'll call you next week about the parking.",
            "Danke! Wir melden uns nächste Woche.",
        )

    @Test
    fun aPromiseToWriteOnceBetterIsNoCondition() =
        visitTakenBack(
            "I've got a temperature. I'll be in touch when I'm back on my feet.",
            "Ich habe Fieber. Ich melde mich, wenn ich wieder fit bin.",
            "J'ai 39 de fièvre. Je te recontacte quand je suis sur pied.",
            "Ho la febbre. La ricontatto quando sto meglio.",
            "I have a fever. I'll be in touch as soon as I'm better.",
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
    fun aPromiseToWriteAboutSomethingElseIsNoSign() =
        visitStays(
            "Dr Hale is off sick this week. We will contact you when your results are in.",
            "Frau Keller ist krank, ich vertrete sie. Ich melde mich, wenn die Laborwerte da sind.",
            "Ma collègue est malade, je la remplace. Je vous rappelle quand vos lunettes sont prêtes.",
        )

    @Test
    fun aSentenceThatKeepsTheVisitOutweighsThem() =
        visitStays(
            "Dr Lee is off sick, sorry. Dr Patel will see you. The time is the same.",
            "Sorry, Tom has the flu and can't do Thursday, so it's just us. Looking forward to it!",
        )
}
