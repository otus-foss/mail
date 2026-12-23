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
        )
}
