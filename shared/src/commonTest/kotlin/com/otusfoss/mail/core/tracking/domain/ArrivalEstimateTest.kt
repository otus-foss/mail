package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.datetime.LocalTime
import kotlinx.datetime.Month
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ArrivalEstimateTest {
    private val day = ArrivalDay(Month.DECEMBER, 10, 2026)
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
    fun regionalDatesAndTimeWindowsUseTheSendersClock() {
        listOf(
            "Livraison prévue le jeudi 10 décembre 2026 entre 14:00 et 16:30",
            "Consegna prevista: giovedì 10 dicembre 2026 dalle 14:00 alle 16:30",
            "Bezorgdatum: donderdag 10 december 2026 tussen 14:00 en 16:30",
            "Fecha de entrega: jueves, 10 de diciembre de 2026 entre 14:00 y 16:30",
            "Przewidywana data dostawy: 10 grudnia 2026 od 14:00 do 16:30",
            "预计送达时间：2026年12月10日 14:00至16:30",
        ).forEach { assertEquals(window, arrival(it), it) }
        assertEquals(ArrivalEstimate(ArrivalDay(Month.JUNE, 10, 2026)), arrival("Livraison prévue le 10 juin 2026"))
        assertEquals(ArrivalEstimate(ArrivalDay(Month.JULY, 10, 2026)), arrival("Livraison prévue le 10 juillet 2026"))
        assertEquals(ArrivalEstimate(ArrivalDay(Month.MARCH, 10, 2026)), arrival("Zustelldatum: 10. März 2026"))
        assertEquals(ArrivalEstimate(day), arrival("Entrega prevista: 10 de dezembro de 2026"))
        assertNull(arrival("Delivery date: 10 marketing 2026"))
        assertNull(arrival("Expected delivery: maybe 10, 2026"))
        assertNull(arrival("预计送达时间：2026年2月30日"))
    }

    @Test
    fun deliveryRangesKeepBothDaysWithoutInventingADeadline() {
        val range = ArrivalEstimate(day, ArrivalDay(Month.DECEMBER, 12, 2026))
        listOf(
            "Liefertermin: 10.–12. Dezember 2026",
            "Voraussichtliche Lieferung: 10.12.2026 bis 12.12.2026",
            "Estimated delivery: Dec 10–12, 2026",
            "Estimated delivery between Thursday, 10 December 2026 and Saturday, 12 December 2026",
            "预计送达时间：2026年12月10日至2026年12月12日",
            "Livraison prévue : 10 au 12 décembre 2026",
        ).forEach { assertEquals(range, arrival(it), it) }
        assertEquals(
            ArrivalEstimate(ArrivalDay(Month.DECEMBER, 31, 2026), ArrivalDay(Month.JANUARY, 2, 2027)),
            arrival("Delivery date: Dec 31, 2026 – Jan 2, 2027"),
        )
        assertNull(arrival("Delivery date: 2026-12-12 – 2026-12-10"))
        assertNull(arrival("Delivery date: Dec 10, 2026 – Dec 32, 2026"))
        assertNull(arrival("Delivery date: Dec 10–12, 2026. Delivery date: Dec 10–14, 2026"))
    }

    @Test
    fun yearlessNoticesNeverUseTheDevicesDate() {
        val short = day.copy(year = null)
        listOf(
            "Livraison prévue le 10 décembre",
            "Expected delivery: 10 Dec",
            "Zustelltag: Donnerstag, 10. Dezember",
            "Voraussichtliche Zustellung: 10.12.",
            "Arrives by December 10",
            "预计送达时间：12月10日",
        ).forEach { assertEquals(ArrivalEstimate(short), arrival(it), it) }
        assertNull(short.date)
        assertEquals(window.copy(day = short), arrival("Delivery date: Dec 10, 14:00–16:30"))
        assertEquals(ArrivalDay(Month.FEBRUARY, 29), arrival("Delivery date: Feb 29")?.day)
        assertNull(arrival("Delivery date: Feb 29, 2025"))
        assertNull(arrival("Delivery date: Feb 30"))
        assertNull(arrival("Delivery date: 10/12"))
        assertNull(arrival("Arrives tomorrow"))
        assertNull(arrival("Arriving Friday"))
        assertNull(arrival("Zustelltag: heute 14:00–16:00"))
        assertEquals(ArrivalEstimate(day), arrival("Expected delivery: Dec 10. Liefertermin: 10.12.2026"))
        assertNull(arrival("Expected delivery: Dec 11. Liefertermin: 10.12.2026"))
        assertNull(arrival("Expected delivery: Dec 10, 2025. Liefertermin: 10.12.2026"))
    }

    @Test
    fun dateRangesWithoutAYearKeepTheMonthAndDayAtBothEnds() {
        val range = ArrivalEstimate(day.copy(year = null), ArrivalDay(Month.DECEMBER, 12))
        assertEquals(range, arrival("Delivery date: Dec 10–12"))
        assertEquals(range, arrival("Liefertermin: 10.–12. Dezember"))
        assertEquals(range, arrival("Delivery date: Dec 10 to Dec 12"))
        assertEquals(
            ArrivalEstimate(ArrivalDay(Month.DECEMBER, 31), ArrivalDay(Month.JANUARY, 2)),
            arrival("Arriving Dec 31 – Jan 2"),
        )
        assertNull(arrival("Delivery date: Dec 12–10"))
        assertNull(arrival("Delivery date: Dec 10–32"))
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
        assertEquals(window, listOf(parcel).estimate(emptyList()))
        assertEquals(
            ArrivalEstimate(day, ArrivalDay(Month.DECEMBER, 11, 2026)),
            listOf(parcel.copy(arrivalUntil = "2026-12-11")).estimate(emptyList()),
        )
        assertNull(listOf(parcel.copy(arrivalUntil = "2026-12-09")).estimate(emptyList()))
        assertNull(listOf(parcel).estimate(listOf("Zustelltag: 11.12.2026")))
        val conflict = Parcel(parcel.number, arrivalFrom = "2026-12-11")
        assertNull(listOf(parcel, conflict).estimate(emptyList()))
        assertEquals(window, listOf(Parcel(parcel.number), parcel).estimate(emptyList()))
    }
}
