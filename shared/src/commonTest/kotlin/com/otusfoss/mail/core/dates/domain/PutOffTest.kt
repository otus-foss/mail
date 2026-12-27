package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** "On décale … : je viendrai le …": the day on which the sender comes replaces the older one. */
class PutOffTest {
    @Test
    fun theDayTheSenderComesIsTheNewOne() =
        PUT_OFF_BY_A_WEEK.forEach {
            assertEquals(
                listOf(LocalDate(2027, 2, 19)),
                withdrawals("Hello", listOf(it), LocalDate(2027, 2, 1)).map { back -> back.except },
                it,
            )
        }

    @Test
    fun theNewDayIsShown() =
        check(*PUT_OFF_BY_A_WEEK.map { DateCase(it, it, "Event 2027-02-19", arrived = "2027-02-01") }.toTypedArray())

    @Test
    fun aDeliveryPutOffLeavesTheVisit() =
        visitStays(
            "On décale la livraison des poignées. Pour les portes, rien ne change.",
            "Rimandiamo la consegna delle sedie, passo giovedì 28 gennaio.",
        )

    @Test
    fun theDayTheSenderOnlyWritesGivesNoVisit() =
        check(mail("Hello", "I need to move it by a week, so I'll email you on Friday 29 January."))
}

private val PUT_OFF_BY_A_WEEK =
    listOf(
        "I need to move it by a week, so I'll come on Friday 19 February.",
        "Wir verschieben das um eine Woche: Wir kommen am Freitag, 19. Februar.",
        "On décale d'une semaine : je viendrai le vendredi 19 février, même heure.",
        "Spostiamo di una settimana: veniamo venerdì 19 febbraio.",
    )
