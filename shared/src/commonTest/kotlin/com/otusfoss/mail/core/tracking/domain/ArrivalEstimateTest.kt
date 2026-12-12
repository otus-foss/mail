package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArrivalEstimateTest {
    private val day = LocalDate(2026, 12, 10)
    private val window = ArrivalEstimate(day, start = LocalTime(14, 0), end = LocalTime(16, 30))
    private val sender = MailSender("Planzer", "info@planzergroup.com", brandDomain = "planzergroup.com")

    private fun arrival(
        text: String,
        title: String = "",
    ) = findShipment(sender, title, listOf("$text\nSendungsnummer: 12345.0012345678"))?.expectedArrival

    @Test
    fun labeledDatesAndTimeWindows() {
        assertEquals(window, arrival("Zustelltag:\nDonnerstag, 10. Dezember 2026\nzwischen 14:00 und 16:30 Uhr"))
        assertEquals(window, arrival("Expected delivery: December 10, 2026 between 2:00 PM and 4:30 PM"))
        assertEquals(window, arrival("Voraussichtliche Zustellung: 10.12.2026, 14:00–16:30"))
        assertEquals(ArrivalEstimate(day), arrival("Delivery date: 2026-12-10"))
        assertEquals(ArrivalEstimate(day), arrival("Zustelldatum: 10.12.2026, 18:00–14:00"))
    }

    @Test
    fun staleAmbiguousAndUnrelatedDatesAreHidden() {
        assertNull(arrival("Order date: 2026-12-10"))
        assertNull(arrival("Delivery date: 12/10/2026"))
        assertNull(arrival("Lieferdatum: 31.02.2026"))
        assertNull(arrival("Lieferdatum: 10.12.2026\nZustelltag: 11.12.2026"))
        assertNull(arrival("Zustelltag: 10.12.2026", "Ihre Sendung wurde zugestellt"))
    }

    @Test
    fun metadataRetainsBothEndpoints() {
        val parcel =
            Parcel(
                "12345.0012345678",
                arrivalFrom = "2026-12-10T14:00:00+01:00",
                arrivalUntil = "2026-12-10T16:30:00+01:00",
            )
        assertEquals(window, parcel.estimate(emptyList()))
        assertEquals(
            ArrivalEstimate(day, LocalDate(2026, 12, 11)),
            parcel.copy(arrivalUntil = "2026-12-11").estimate(emptyList()),
        )
        assertNull(parcel.copy(arrivalUntil = "2026-12-09").estimate(emptyList()))
        assertNull(parcel.estimate(listOf("Zustelltag: 11.12.2026")))
    }
}
