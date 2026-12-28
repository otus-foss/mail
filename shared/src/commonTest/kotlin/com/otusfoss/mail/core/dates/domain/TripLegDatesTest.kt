package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.data.htmlToText
import kotlin.test.Test

/** A leg of a trip: its day and its time to leave, however the cells are cut. */
class TripLegDatesTest {
    private val out = "Event 2027-04-03 11:25"

    @Test
    fun aWayBackShowsATripInAMailThatSpeaksOfAnOrder() =
        check(
            mail("Your order", legs("Outbound", "Saturday 3 April 2027", "Return"), "Event 2027-04-03 09:14"),
            mail("Ihre Bestellung", legs("Hinfahrt", "03.04.2027", "Rückfahrt"), "Event 2027-04-03 09:14"),
            mail("Votre commande", legs("Aller", "3 avril 2027", "Retour"), "Event 2027-04-03 09:14"),
            mail("Il tuo ordine", legs("Andata", "3 aprile 2027", "Ritorno"), "Event 2027-04-03 09:14"),
        )

    @Test
    fun aGiftCardInAnOrderIsNoTicket() =
        check(
            mail("Your order", "1 x car seat, 1 x gift card\nDeparture: 18 January 2027\nArrival: 21 January 2027"),
            mail("Votre commande", "1 x billet cadeau\nDépart : 18 janvier 2027\nArrivée : 21 janvier 2027"),
            mail("Il tuo ordine", "1 x biglietto regalo\nPartenza: 18 gennaio 2027\nArrivo: 21 gennaio 2027"),
        )

    @Test
    fun aBlockInAMailThatAsksForASignUpIsNotBooked() =
        check(
            mail("Free webinar", "When: Thursday 21 January 2027, 17:00\nWhere: online\nSave your seat"),
            mail("Webinar gratis", "Datum: 21.01.2027\nBeginn: 17:00 Uhr\nPlätze: wenige\nJetzt anmelden"),
            mail("Webinaire gratuit", "Date : 21 janvier 2027\nDébut : 17h00\nPlaces limitées\nInscrivez-vous"),
            mail("Webinar gratuito", "Data: 21 gennaio 2027\nInizio: 17:00\nPosti limitati\nIscriviti"),
        )

    @Test
    fun aLegsTimeMayStandUnderItsFlightNumber() =
        check(
            mail("Your flight", "Outbound, Saturday 3 April 2027\nAX 418\n11:25 Aadorf\n13:10 Buchs", out),
            mail("Deine Fahrkarte", "Hinfahrt am 03.04.2027\nHalt\tZeit\nAadorf\tab 11:25\nBuchs\tan 13:10", out),
            mail("Votre vol", "Aller, 3 avril 2027\nAX 418\n11h25 Aadorf", out),
            mail("Il tuo volo", "Andata, sabato 3 aprile 2027\nAX 418\n11:25 Aadorf", out),
        )

    @Test
    fun aWordForLeavingOverADayAndItsTimeIsALeg() =
        check(
            mail("Your van", "COLLECT\nSat 3 April 2027\n11:25\nDepot\nRETURN\nMon 5 April 2027\n11:00", out),
            mail("Dein Flug", "Abflug\nAadorf\n3. April 2027\n11:25", out),
            mail("Votre billet", "Départ\n3 avril 2027\n11:25", out),
            mail("Votre voyage", "ALLER\nSamedi 3 avril 2027\nDépart 11:25 Aadorf\nArrivée 13:10 Buchs", out),
            mail("Il tuo biglietto", "ANDATA\nPorto Aadorf\nsab 3 aprile 2027\n11:25", out),
        )

    @Test
    fun aDepartureColumnGivesItsTimeWhenNoColumnIsHeadedTime() =
        check(
            mail("Dein Flug", flights("Flug|Datum|Von|Nach"), out),
            mail("Your flight", flights("Flight|Date|From|To"), out),
            mail("Votre vol", flights("Vol|Date|De|A"), out),
            mail("Il tuo volo", flights("Volo|Data|Da|A"), out),
        )

    @Test
    fun aHireWithItsWayBackIsBookedAndATimeMaySayItLeaves() =
        check(
            mail("Transporter gebucht", "ABHOLUNG\n03.04.2027\n11:25 Uhr\nDepot\nRÜCKGABE\n05.04.2027", out),
            mail("Furgone prenotato", "RITIRO\n3 aprile 2027\n11:25\nDeposito\nRICONSEGNA\n5 aprile 2027", out),
            mail("Your e-ticket", "Outward: 3 April 2027\nStation\tTime\nAadorf\tdep 11:25", out),
        )

    @Test
    fun aDayWithAPriceAndAnOrderToBookIsSoldNotBooked() =
        check(
            mail("Spring season", "Departure\n3 April 2027\n11:25\nFrom £49. Book now."),
            mail("Voyages de printemps", "Départ\n3 avril 2027\n11h25\nDès 49 €. Réservez vite."),
        )

    @Test
    fun eachLegHasItsOwnDayAndTimeAndTheWayOutIsTheDate() =
        check(
            mail(
                "Your flight",
                "Outbound\nDate: 3 April 2027\nTime: 11:25\nReturn\nDate: 6 April 2027\nDeparture: 17:40",
                out,
            ),
        )

    private fun flights(headings: String) =
        listOf(headings, "AX 418|3.4.2027|Aadorf 11:25|Buchs 13:10")
            .joinToString("", "<table>", "</table>") { row ->
                row.split("|").joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
            }.htmlToText(markCells = true)

    private fun legs(
        out: String,
        day: String,
        back: String,
    ) = (
        "<table><tr><td>$out</td><td>$day</td></tr><tr><td>09:14</td><td>Aadorf</td></tr></table>" +
            "<table><tr><td>$back</td><td>$day</td></tr><tr><td>18:46</td><td>Buchs</td></tr></table>"
    ).htmlToText(markCells = true)

    @Test
    fun theDepartureColumnGivesTheTimeOfALeg() =
        check(
            mail(
                "Your flight",
                "Outbound, Saturday 3 April 2027\nBoarding  Departure  Arrival\n08:00  08:40  10:00",
                "Event 2027-04-03 08:40",
            ),
            mail(
                "Your flight",
                "Outbound, Saturday 3 April 2027\nArrival  Departure\n10:00  08:40",
                "Event 2027-04-03 08:40",
            ),
            mail("Your flight", "Outbound, Saturday 3 April 2027\nBoarding  Arrival\n08:00  10:00"),
            mail("Your flight", boardingTable(), "Event 2027-04-03 08:40"),
        )

    private fun boardingTable() =
        (
            "<p>Outbound, Saturday 3 April 2027</p>" +
                "<table><tr><th>Flight</th><th>Gate</th><th>Boarding</th><th>Departure</th></tr>" +
                "<tr><td>AX 418</td><td>A62</td><td>08:00</td><td>08:40</td></tr></table>"
        ).htmlToText(markCells = true)
}
