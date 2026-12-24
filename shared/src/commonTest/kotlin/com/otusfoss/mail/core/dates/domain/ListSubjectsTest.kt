package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test
import kotlin.test.assertEquals

/** Which subjects of a mailing list's mail are worth reading it for. */
class ListSubjectsTest {
    private fun left(vararg subjects: String) = subjects.filterNot(::listSubjectMayGiveDates)

    private fun read(vararg subjects: String) = subjects.filter(::listSubjectMayGiveDates)

    @Test
    fun aSubjectThatCallsAnEventOffIsRead() =
        assertEquals(
            emptyList(),
            left(
                "Event cancelled",
                "Your show was canceled",
                "Concert postponed",
                "The talk has moved",
                "Tonight's class is called off",
                "Veranstaltung abgesagt",
                "Abgesagte Vorstellung am Freitag",
                "Stornierung Ihrer Bestellung",
                "Konzert verschoben",
                "Lesung verlegt",
                "Der Kurs entfällt",
                "Heute fällt aus: Lauftreff",
                "Spectacle annulé",
                "Concerts annulés",
                "Soirée reportée",
                "Atelier déplacé",
                "Evento annullato",
                "Spettacolo cancellato",
                "Concerto rinviato",
                "Lezioni posticipate",
            ),
        )

    @Test
    fun aSubjectAboutABillOrABookingIsRead() =
        assertEquals(emptyList(), left("Your invoice", "Ihre Buchungsbestätigung", "Votre abonnement", "Biglietti"))

    @Test
    fun otherNewsIsLeft() =
        assertEquals(
            emptyList(),
            read(
                "This week in your garden",
                "Free cancellation on every order",
                "We have moved to a new office",
                "Neue Rezepte für den Herbst",
                "Les nouveautés de la semaine",
                "Le novità della settimana",
                "Re: Event cancelled",
            ),
        )
}
