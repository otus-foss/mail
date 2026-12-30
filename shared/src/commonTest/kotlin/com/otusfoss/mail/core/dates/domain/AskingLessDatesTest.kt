package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Sentences with a date that ask the reader for nothing. */
class AskingLessDatesTest {
    @Test
    fun aNoteIsNoRequest() =
        check(
            tuesday("note", "Please note that the contractor will complete the work by 26 February 2027."),
            tuesday("reach", "Please note that your payment will reach your account by 20 January 2027."),
            tuesday("beachten", "Bitte beachten Sie, dass die Arbeiten bis 26. Februar 2027 dauern."),
            tuesday("noter", "Veuillez noter que les travaux dureront jusqu'au 26 février 2027."),
            tuesday("notare", "Si prega di notare che i lavori finiranno entro il 26 febbraio 2027."),
        )

    @Test
    fun anOfferOrAPetition() =
        check(
            tuesday("sign up", "Big news: sign up by January 31, 2027.", subject = "Your free trial"),
            tuesday("register", "Register by 31 January 2027 and save."),
            tuesday("petition", "Sign the petition by 31 January 2027."),
            tuesday("free trial", "Start your free trial, sign up by January 31.", subject = "Your free trial"),
            tuesday("course", "Please register for the course by 31 January 2027.", "Due 2027-01-31"),
        )

    @Test
    fun returningAnOrder() =
        check(
            tuesday("imperative", "Return any item by 14 February 2027.", subject = "Your order 4411"),
            tuesday("may", "Please return items by 14 February 2027.", subject = "Your order 4411"),
        )

    @Test
    fun someoneElsesObligation() =
        check(
            tuesday("accountant", "The annual report must be filed by 31 March 2027. Our accountant is on it."),
            tuesday("the report", "The annual report must be filed by 31 March 2027."),
            tuesday("yours", "Your tax return must be filed by 31 March 2027.", "Due 2027-03-31"),
        )

    @Test
    fun aQuestionThatIsAnsweredOrAboutAnOpinion() =
        check(
            tuesday("yes", "Can you return a gift by 14 February 2027? Yes, with the gift receipt."),
            tuesday("ja", "Kann ich bis 14. Februar 2027 bezahlen? Ja, jederzeit."),
            tuesday("survey", "Could you answer our survey by 14 February 2027?"),
            tuesday("demo", "Are you free for a demo by 14 February 2027?"),
        )
}
