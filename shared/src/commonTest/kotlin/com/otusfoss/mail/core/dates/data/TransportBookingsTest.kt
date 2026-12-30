package com.otusfoss.mail.core.dates.data

import kotlin.test.Test
import kotlin.test.assertEquals

class TransportBookingsTest {
    @Test
    fun aReturnFlightHasOneDateForEachLeg() {
        fun leg(
            number: String,
            from: String,
            to: String,
            departure: String,
            arrival: String,
        ) = """{"@type":"FlightReservation","reservationNumber":"XK7Q2P",
            "reservationStatus":"http://schema.org/ReservationConfirmed",
            "underName":{"@type":"Person","name":"Alex Example"},
            "reservationFor":{"@type":"Flight","flightNumber":"$number",
              "airline":{"@type":"Airline","name":"Example Air","iataCode":"EA"},
              "departureAirport":{"@type":"Airport","name":"$from"},"departureTime":"$departure",
              "arrivalAirport":{"@type":"Airport","name":"$to"},"arrivalTime":"$arrival"}}"""
        val home = "Zürich Airport"
        val away = "London Heathrow"
        val back = leg("319", away, home, "2027-03-19T18:05:00+00:00", "2027-03-19T20:50:00+01:00")
        val out = leg("318", home, away, "2027-03-12T09:40:00+01:00", "2027-03-12T11:25:00+00:00")

        assertEquals(
            listOf(
                "2027-03-12 | 09:40 | +01:00 | Zürich Airport to London Heathrow | XK7Q2P|318",
                "2027-03-19 | 18:05 | Z | London Heathrow to Zürich Airport | XK7Q2P|319",
            ),
            bookings(jsonLdMail("[$back,$out]"), "Out 12.03.2027 09:40", "Back 19.03.2027 18:05 to 20:50").lines(),
        )
    }

    @Test
    fun eachEntryOfReservationForIsAReservationOfItsOwn() {
        fun flight(
            number: String,
            day: String,
        ) = """{"@type":"Flight","flightNumber":"$number","departureTime":"${day}T09:00"}"""
        val both = "${flight("EA318", "2027-03-12")},${flight("EA319", "2027-03-19")}"
        val json = """{"@type":"FlightReservation","reservationNumber":"XK7Q2P","reservationFor":[$both]}"""
        assertEquals(
            listOf("2027-03-12", "2027-03-19"),
            bookings(jsonLdMail(json)).dates.map { it.day.toString() },
        )
        val cancelled = json.replace(""""reservationFor"""", """"reservationStatus":"Cancelled","reservationFor"""")
        assertEquals(2, bookings(jsonLdMail(cancelled)).calledOff.size)
        val many = (1..80).joinToString { flight("EA$it", "2027-03-12").replace("09:00", "09:${10 + it % 50}") }
        val capped = json.replace(both, many)
        assertEquals(50, bookings(jsonLdMail(capped)).dates.size)
    }

    @Test
    fun twoPassengersOnOneFlightMakeOneDate() {
        fun passenger(name: String) =
            """
            <div itemscope itemtype="http://schema.org/FlightReservation">
              <meta itemprop="reservationNumber" content="QZ 41 RT">
              <link itemprop="reservationStatus" href="http://schema.org/Confirmed">
              <div itemprop="underName" itemscope itemtype="http://schema.org/Person">
                <span itemprop="name">$name</span>
              </div>
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/Flight">
                <meta itemprop="flightNumber" content="EA1450">
                <div itemprop="airline" itemscope itemtype="http://schema.org/Airline">
                  <meta itemprop="iataCode" content="EA">
                </div>
                <div itemprop="departureAirport" itemscope itemtype="http://schema.org/Airport">
                  <span itemprop="iataCode">ZRH</span>
                </div>
                <meta itemprop="departureTime" content="2027-05-02T07:15:00+02:00">
                <div itemprop="arrivalAirport" itemscope itemtype="http://schema.org/Airport">
                  <span itemprop="iataCode">LIS</span>
                </div>
                <time itemprop="arrivalTime" datetime="2027-05-02T09:10:00+01:00">09:10</time>
              </div>
            </div>
            """

        assertEquals(
            listOf("2027-05-02 | 07:15 | +02:00 | 175 | ZRH to LIS | QZ41RT|1450"),
            bookings(microdataMail(passenger("Alex Example") + passenger("Sam Sample"))).lines(),
        )
    }

    @Test
    fun aTripIsMeasuredOnlyBetweenInstants() {
        fun minutes(
            departure: String,
            arrival: String,
            text: String = "",
            type: String = "FlightReservation",
        ) = bookings(
            jsonLdMail(
                """{"@type":"$type","reservationFor":{"name":"N","departureTime":"$departure","arrivalTime":"$arrival",
                "startDate":"$departure","endDate":"$arrival"}}""",
            ),
            text,
        ).dates.single().minutes

        assertEquals(225, minutes("2027-03-12T09:40+01:00", "2027-03-12T11:25-01:00"))
        // Two local clocks, or one marked as UTC, can lie in two time zones.
        assertEquals(null, minutes("2027-03-12T09:40", "2027-03-12T11:25"))
        assertEquals(null, minutes("2027-03-12T09:40+01:00", "2027-03-12T11:25"))
        assertEquals(null, minutes("2027-03-12T09:40+01:00", "2027-03-12T11:25+00:00"))
        assertEquals(null, minutes("2027-03-12T09:40Z", "2027-03-12T11:25Z", "12.03.2027 09:40, lands 11:25"))
        // Both ends printed on the device's clock are two moments.
        assertEquals(105, minutes("2027-03-12T08:40Z", "2027-03-12T10:25Z", "12.03.2027 09:40, lands 11:25"))
        assertEquals(null, minutes("2027-03-12T08:40Z", "2027-03-12T10:25Z", "12.03.2027 09:40"))
        // An event is in one place, so its clocks measure it.
        assertEquals(105, minutes("2027-03-12T09:40", "2027-03-12T11:25", type = "EventReservation"))
    }

    @Test
    fun aRailwayTicketNamesItsStationsAndTrain() {
        val json =
            """{"@type":"TrainReservation","reservationNumber":"r 8812",
            "reservationFor":{"@type":"TrainTrip","trainNumber":"EC 317",
              "departureStation":{"@type":"TrainStation","name":"Zürich HB"},
              "arrivalStation":{"@type":"TrainStation","name":"Milano Centrale"},
              "departureTime":"2027-02-08T07:33:00+01:00","arrivalTime":"2027-02-08T10:50:00+01:00"}}"""
        assertEquals(
            listOf("2027-02-08 | 07:33 | +01:00 | 197 | Zürich HB to Milano Centrale | R8812|ec317"),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="https://schema.org/TrainReservation">
              <div itemprop="reservationFor" itemscope itemtype="https://schema.org/TrainTrip">
                <span itemprop="trainNumber">IR 46</span>
                from <b itemprop="departureStation">Bern</b> to <b itemprop="arrivalStation">Lugano</b>
                <meta itemprop="departureTime" content="2027-02-12 16:02">
                <meta itemprop="arrivalTime" content="2027-02-12T18:59">
              </div>
            </div>
            """
        assertEquals(
            listOf("2027-02-12 | 16:02 | Bern to Lugano"),
            bookings(microdataMail(microdata)).lines(),
        )
    }

    @Test
    fun aBusTicketWithoutALineNumberKeepsItsRouteAsItsKey() {
        val json =
            """{"@type":"BusReservation","reservationNumber":"FB-2231",
            "reservationFor":{"@type":"BusTrip","busNumber":"N17",
              "departureBusStop":{"@type":"BusStop","name":"Genève, gare routière"},
              "arrivalBusStop":{"@type":"BusStop","name":"Lyon Perrache"},
              "departureTime":"2027-04-02T23:15:00+0200","arrivalTime":"2027-04-03T06:40:00+0200"}}"""
        assertEquals(
            listOf("2027-04-02 | 23:15 | +02:00 | 445 | Genève, gare routière to Lyon Perrache | FB-2231|n17"),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="http://schema.org/BusReservation">
              <meta itemprop="reservationNumber" content="abc">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/BusTrip">
                <div itemprop="departureBusStop" itemscope itemtype="http://schema.org/BusStop">
                  <span itemprop="name">Basel SBB</span></div>
                <div itemprop="arrivalBusStop" itemscope itemtype="http://schema.org/BusStop">
                  <span itemprop="name">Freiburg ZOB</span></div>
                <meta itemprop="departureTime" content="2027-04-10T08:00:00">
              </div>
            </div>
            """
        assertEquals(
            listOf("2027-04-10 | 08:00 | Basel SBB to Freiburg ZOB | ABC|basel sbb to freiburg zob"),
            bookings(microdataMail(microdata)).lines(),
        )
    }

    @Test
    fun aBoatTripNamesItsTerminals() {
        val json =
            """{"@type":"BoatReservation","reservationNumber":"SH77",
            "reservationFor":{"@type":"BoatTrip",
              "departureBoatTerminal":{"@type":"BoatTerminal","name":"Luzern Bahnhofquai"},
              "arrivalBoatTerminal":{"@type":"BoatTerminal","name":"Vitznau"},
              "departureTime":"2027-06-05T10:12:00+02:00","arrivalTime":"2027-06-05T11:05:00+02:00"}}"""
        assertEquals(
            listOf(
                "2027-06-05 | 10:12 | +02:00 | 53 | Luzern Bahnhofquai to Vitznau | SH77|luzern bahnhofquai to vitznau",
            ),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="http://schema.org/BoatReservation">
              <div itemprop="reservationFor" itemscope itemtype="http://schema.org/BoatTrip">
                <div itemprop="departureBoatTerminal" itemscope itemtype="http://schema.org/BoatTerminal">
                  <span itemprop="name">Calais</span></div>
                <time itemprop="departureTime" datetime="2027-07-11T13:45">13:45</time>
              </div>
            </div>
            """
        // Without the arrival terminal there is no title.
        assertEquals(listOf("2027-07-11 | 13:45"), bookings(microdataMail(microdata)).lines())
    }

    @Test
    fun aTaxiIsNamedByItsProvider() {
        val json =
            """{"@type":"TaxiReservation","reservationNumber":"T-5","pickupTime":"2027-01-20T05:45:00+01:00",
            "pickupLocation":{"@type":"Place","name":"Beispielweg 1"},
            "reservationFor":{"@type":"Taxi","provider":{"@type":"Organization","name":"City Cab Example"}}}"""
        assertEquals(
            listOf("2027-01-20 | 05:45 | +01:00 | City Cab Example | T-5|city cab example"),
            bookings(jsonLdMail(json)).lines(),
        )

        val microdata =
            """
            <div itemscope itemtype="http://schema.org/TaxiReservation">
              <meta itemprop="pickupTime" content="2027-01-22T18:30">
              <div itemprop="provider" itemscope itemtype="http://schema.org/Organization">
                <span itemprop="name">Example Taxi AG</span>
              </div>
            </div>
            """
        assertEquals(listOf("2027-01-22 | 18:30 | Example Taxi AG"), bookings(microdataMail(microdata)).lines())
    }
}
