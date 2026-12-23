package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A later mail takes a bill's due date back, in whatever order it says that the bill is off or paid. */
class BillOffFormsTest {
    @Test
    fun theSenderCancelsTheBillInTheFirstPerson() =
        assertEquals(
            listOf(true, true),
            listOf(
                "Ich habe die Rechnung 4471 storniert. Sie müssen nichts bezahlen.",
                "Die Rechnung habe ich storniert, Sie müssen nichts bezahlen.",
            ).map(::takesTheBillBack),
        )

    @Test
    fun aBillNamedByItsMonthIsSettled() = assertEquals(true, takesTheBillBack("La facture de juin est donc réglée."))

    @Test
    fun anotherFirmsBillLeavesIt() =
        assertEquals(false, takesTheBillBack("Die Rechnung der Firma Muster haben wir storniert, sie war doppelt."))

    private fun takesTheBillBack(text: String): Boolean =
        withdrawals("Hello", listOf(text), LocalDate(2027, 1, 12)).any { it.kind == DateKind.Due }
}
