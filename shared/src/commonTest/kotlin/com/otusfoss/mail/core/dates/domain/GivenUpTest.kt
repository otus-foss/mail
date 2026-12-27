package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Ways of giving a visit up that name neither "cancelled" nor a day. */
class GivenUpTest {
    @Test
    fun aCancellationTakenNoteOfTakesTheVisitBack() =
        visitTakenBack(
            "Your cancellation has been received.",
            "Danke für Ihre Absage.",
            "Votre annulation est bien prise en compte.",
            "La Sua cancellazione è confermata.",
        )

    @Test
    fun aBookingTakenOutTakesItBack() =
        visitTakenBack(
            "I've taken you off Thursday's list.",
            "Ich habe Sie ausgetragen.",
            "J'ai libéré votre créneau.",
            "Your place has been given to someone else.",
            "Ihr Termin wurde anderweitig vergeben.",
        )

    @Test
    fun aPlaceGivenToSomeoneElseTakesItBack() =
        visitTakenBack(
            "We had to give your place to someone else.",
            "I've given your appointment to another patient.",
            "Wir haben Ihren Platz anderweitig vergeben.",
            "Nous avons dû donner votre place à quelqu'un d'autre.",
            "Abbiamo dovuto dare il suo posto a un'altra persona.",
        )

    @Test
    fun somethingThatCameUpTakesItBack() =
        visitTakenBack(
            "Something has come up at work.",
            "Mir ist leider etwas dazwischengekommen.",
            "J'ai un empêchement.",
            "Ho avuto un imprevisto.",
        )

    @Test
    fun aListOfReadersARuleAndAConditionLeaveIt() =
        visitStays(
            "We've removed you from our mailing list.",
            "Your cancellation fee cover starts today.",
            "If something has come up, just ring us.",
            "After ten minutes we may have to give your place to someone else.",
            "If you are late we have to give your place to someone else.",
        )

    @Test
    fun aNewSeatOrGateLeavesTheFlight() =
        visitStays(
            "Your seat has been moved to 14C.",
            "Your departure gate has been moved from B12 to B14.",
            "Ihr Sitzplatz wurde auf 14C verlegt.",
        )

    @Test
    fun aDenialKeepsThePlace() =
        visitStays(
            "We have not removed you from the list.",
            "We have not given your place to someone else.",
            "Wir haben Ihren Platz nicht anderweitig vergeben.",
            "Nous n'avons pas libéré votre place.",
            "Non abbiamo disdetto il tavolo.",
            "We have not changed our plans.",
        )

    @Test
    fun aBookingOrItsFeeThatWasAcceptedStays() =
        visitStays(
            "We've taken your reservation.",
            "We have taken your booking fee.",
            "J'ai libéré la salle.",
            "La ringrazio, ho liberato il parcheggio.",
        )

    @Test
    fun aDateThatMayNotHoldIsGivenUp() = visitTakenBack("We may need a new date.")

    @Test
    fun aDenialFurtherOffTakesNothingBack() =
        visitTakenBack(
            "As we have not heard from you we have given your place to someone else.",
            "We've taken your booking out of the diary.",
        )
}
