package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.data.htmlToText
import kotlin.test.Test

/** A leg's heading with its day, over rows that each open with a time. */
class TripLegDatesTest {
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

    private fun legs(
        out: String,
        day: String,
        back: String,
    ) = (
        "<table><tr><td>$out</td><td>$day</td></tr><tr><td>09:14</td><td>Aadorf</td></tr></table>" +
            "<table><tr><td>$back</td><td>$day</td></tr><tr><td>18:46</td><td>Buchs</td></tr></table>"
    ).htmlToText(markCells = true)
}
