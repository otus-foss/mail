package com.otusfoss.mail.core.dates.data

import kotlin.test.Test
import kotlin.test.assertEquals

class VisitBookingsTest {
    @Test
    fun aConcertsLocalTimeMarkedAsUtcCountsAsPrinted() {
        val json =
            """{"@context":"https://schema.org","@type":"EventReservation","reservationNumber":"tk-99",
            "reservationFor":{"@type":"MusicEvent","name":"The Paper Lanterns",
              "startDate":"2027-03-12T20:00:00Z","endDate":"2027-03-12T23:00:00Z",
              "location":{"@type":"Place","name":"Halle 7"}}}"""
        val title = "The Paper Lanterns | TK-99|the paper lanterns"
        assertEquals(
            listOf("2027-03-12 | 20:00 | 180 | $title"),
            bookings(jsonLdMail(json), "12 March 2027, show starts at 20:00.").lines(),
        )
        // With the doors' time beside the day too, only the day is sure.
        assertEquals(
            listOf("2027-03-12 | $title"),
            bookings(jsonLdMail(json), "12 March 2027\nDoors 19:00. Show starts at 20:00.").lines(),
        )
    }

    @Test
    fun aLondonShowKeepsItsZeroOffset() {
        val microdata =
            """
            <div itemscope itemtype="http://schema.org/EventReservation">
              <meta itemprop="reservationNumber" content="LDN31">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/TheaterEvent">
                <h2 itemprop="name">An Evening at the
                  Example Theatre</h2>
                <meta itemprop="startDate" content="2027-02-20T19:30:00+00:00">
              </div>
            </div>
            """
        assertEquals(
            listOf(
                "2027-02-20 | 19:30 | Z | An Evening at the Example Theatre | LDN31|an evening at the example theatre",
            ),
            bookings(
                microdataMail(microdata),
                "20 February 2027, curtain up at 7:30 PM",
                zone = "Europe/London",
            ).lines(),
        )
    }

    @Test
    fun aHotelStayWithDaysOnlyCoversItsFirstAndLastDay() {
        val json =
            """{"@type":"LodgingReservation","reservationNumber":"H-1029",
            "reservationFor":{"@type":"LodgingBusiness","name":"Hotel Seeblick"},
            "checkinDate":"2027-05-14","checkoutDate":"2027-05-17"}"""
        assertEquals(
            listOf("2027-05-14 | 5760 | Hotel Seeblick | H-1029|hotel seeblick"),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="http://schema.org/LodgingReservation">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/Hotel">
                <span itemprop="name">Pension Beispiel</span>
              </div>
              <meta itemprop="checkinTime" content="2027-05-20T15:00:00+02:00">
              <meta itemprop="checkoutTime" content="2027-05-22T11:00:00+02:00">
            </div>
            """
        assertEquals(
            listOf("2027-05-20 | 15:00 | +02:00 | 2640 | Pension Beispiel"),
            bookings(microdataMail(microdata)).lines(),
        )
    }

    @Test
    fun aTableBookingStartsAtItsTime() {
        val json =
            """{"@type":"FoodEstablishmentReservation","reservationNumber":"OT 4","partySize":"2",
            "reservationFor":{"@type":"FoodEstablishment","name":"Trattoria Esempio"},
            "startTime":"2027-02-14T19:30:00+01:00"}"""
        assertEquals(
            listOf("2027-02-14 | 19:30 | +01:00 | Trattoria Esempio | OT4|trattoria esempio"),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="http://schema.org/FoodEstablishmentReservation">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/FoodEstablishment">
                <span itemprop="name">Gasthof Muster</span></div>
              <time itemprop="startTime" datetime="2027-02-18T12:15">12:15</time>
              <time itemprop="endTime" datetime="2027-02-18T14:00">14:00</time>
            </div>
            """
        assertEquals(listOf("2027-02-18 | 12:15 | 105 | Gasthof Muster"), bookings(microdataMail(microdata)).lines())
    }

    @Test
    fun aRentalCarIsNamedByTheCarOrItsCompany() {
        val json =
            """{"@type":"RentalCarReservation","reservationNumber":"RC1",
            "reservationFor":{"@type":"RentalCar","rentalCompany":{"@type":"Organization","name":"Example Rent"}},
            "pickupTime":"2027-07-01T09:00:00+02:00","dropoffTime":"2027-07-05T09:00:00+02:00"}"""
        assertEquals(
            listOf("2027-07-01 | 09:00 | +02:00 | 5760 | Example Rent | RC1|example rent"),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="http://schema.org/RentalCarReservation">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/RentalCar">
                <span itemprop="name">Compact car or similar</span></div>
              <meta itemprop="pickupTime" content="2027-08-02T14:00">
              <meta itemprop="dropoffTime" content="2027-08-03T14:00">
            </div>
            """
        assertEquals(
            listOf("2027-08-02 | 14:00 | 1440 | Compact car or similar"),
            bookings(microdataMail(microdata)).lines(),
        )
    }

    @Test
    fun aPackageHoldsItsThreePartsUnderOneNumber() {
        val json =
            """{"@type":"ReservationPackage","reservationNumber":"PKG 5521","subReservation":[
              {"@type":"FlightReservation","reservationFor":{"@type":"Flight","flightNumber":"EA 80",
                "departureTime":"2027-09-03T07:00:00+02:00"}},
              {"@type":"LodgingReservation","reservationFor":{"@type":"Hotel","name":"Hotel Exemple"},
                "checkinDate":"2027-09-03","checkoutDate":"2027-09-07"},
              {"@type":"RentalCarReservation","reservationFor":{"@type":"RentalCar","name":"Estate"},
                "pickupTime":"2027-09-03T10:30"}]}"""
        assertEquals(
            listOf(
                "2027-09-03 | 7200 | Hotel Exemple | PKG5521|hotel exemple",
                "2027-09-03 | 07:00 | +02:00 | PKG5521|80",
                "2027-09-03 | 10:30 | Estate | PKG5521|estate",
            ),
            bookings(jsonLdMail(json)).lines(),
        )
    }

    @Test
    fun bareEventsFlightsAndInvoicesAreAdvertising() {
        val json =
            """[{"@type":"Event","name":"Spring sale night","startDate":"2027-03-01T18:00:00+01:00"},
            {"@type":"Flight","departureTime":"2027-03-02T10:00:00+01:00"},
            {"@type":"Invoice","paymentDueDate":"2027-03-03"},
            {"@type":"Offer","validThrough":"2027-03-04"}]"""
        assertEquals(emptyList(), bookings(jsonLdMail(json)).dates)
    }

    @Test
    fun aBrokenScriptDoesNotTakeTheGoodOneAlong() {
        val broken = """<script type="application/ld+json">{"@type":"EventReservation",,}</script>"""
        assertEquals(
            listOf("2027-03-12 | 20:00 | +01:00 | The Paper Lanterns"),
            bookings(broken + concert("2027-03-12T20:00:00+01:00")).lines(),
        )
    }
}
