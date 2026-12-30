package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** A moved visit's new day in a block, which the words for the move must not take. */
class MovedBlockDatesTest {
    @Test
    fun theNewDayOfABlockStandsWithItsHour() =
        check(
            mail(
                "Ihr Termin wurde verschoben",
                "Hier Ihr neuer Termin:\nTag: Freitag, 19. Februar 2027\nZeit: 17.30 Uhr",
                "Event 2027-02-19 17:30",
            ),
            mail(
                "La tua visita è stata spostata",
                "Ecco il nuovo appuntamento:\nTarga\tAB123CD\nGiorno\tgiovedì 4 marzo 2027\nOra\t9:30",
                "Event 2027-03-04 09:30",
            ),
            mail(
                "Your visit has been rescheduled",
                "Here are the new details:\nVisit date\tFriday 19 February 2027\nArrival window\t1pm to 6pm",
                "Event 2027-02-19 13:00 300m",
            ),
            mail(
                "Changement de date de votre rendez-vous",
                "Nouvelle date : vendredi 12 mars 2027\nHeure : 11h15",
                "Event 2027-03-12 11:15",
            ),
            mail(
                "Your lesson has moved",
                "New visit: Tuesday 23 February 2027\nTime: 2pm",
                "Event 2027-02-23 14:00",
            ),
            mail(
                "Verschiebung: Der Hausfreund",
                "Die Vorstellung wird verschoben.\nNeues Datum\tBeginn\tPlätze\n" +
                    "Freitag, 26. Februar 2027\t20.00 Uhr\tunverändert",
                "Event 2027-02-26 20:00",
            ),
        )

    @Test
    fun aDayThatIsAskedOrOfferedDoesNotStandAsNew() =
        check(
            mail(
                "Ihr Termin wird verschoben",
                "Passt Ihnen dieser neue Termin?\nTag: Freitag, 19. Februar 2027\nZeit: 17.30 Uhr",
            ),
            mail(
                "La tua visita è stata spostata",
                "Ecco il nuovo appuntamento che proponiamo:\nGiorno\tgiovedì 4 marzo 2027\nOra\t9:30",
            ),
            mail(
                "Your visit has been postponed",
                "The new date is to be confirmed. The old one:\nVisit date\tFriday 19 February 2027\nTime\t2pm",
            ),
        )
}
