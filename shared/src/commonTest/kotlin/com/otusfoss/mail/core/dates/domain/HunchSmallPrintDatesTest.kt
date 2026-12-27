package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Small print beside a clear day leaves it. Every mail arrives on Wednesday 20 January 2027. */
class HunchSmallPrintDatesTest {
    @Test
    fun aTableThatMayBeGivenAwayLaterStaysBooked() =
        verify(
            shows(
                "Event 2027-02-05 19:30",
                "Your table is booked for 5 February at 19:30. Your table may be released after 15 minutes.",
                "Your table is booked for 5 February at 19:30. We may release your table 15 minutes after the " +
                    "booking time.",
                "Your table is booked for 5 February at 19:30. Your reservation may be cancelled after 15 minutes.",
            ),
            shows(
                "Event 2027-02-05 19:30",
                "Ihr Tisch ist am 5. Februar um 19:30 Uhr reserviert. Der Tisch wird unter Umständen nach 15 " +
                    "Minuten vergeben.",
            ),
            shows(
                "Event 2027-02-05 19:30",
                "Votre table est réservée le 5 février à 19h30. Votre table pourrait être libérée après 15 minutes.",
            ),
            shows(
                "Event 2027-02-05 19:30",
                "La sua prenotazione è per il 5 febbraio alle 19:30. Il tavolo potrebbe essere riassegnato dopo " +
                    "15 minuti.",
            ),
        )

    @Test
    fun aFeeForCallingOffCallsNothingOff() =
        verify(
            shows(
                "Event 2027-01-28 14:30",
                "Your appointment is on 28 January at 14:30. Cancelling your appointment may result in a fee.",
                "Your appointment is on 28 January at 14:30. Missed or cancelled appointments may be charged in full.",
                "Your appointment is on 28 January at 14:30. A cancelled booking may not be refunded.",
            ),
            shows(
                "Event 2027-01-28 14:00",
                "Ihr Termin ist am 28. Januar um 14 Uhr. Nicht rechtzeitig abgesagte Termine könnten in " +
                    "Rechnung gestellt werden.",
            ),
            shows(
                "Event 2027-01-28 10:30",
                "Votre rendez-vous est le 28 janvier à 10h30. Un rendez-vous annulé tardivement pourrait être facturé.",
            ),
            shows(
                "Event 2027-01-28 15:00",
                "Il suo appuntamento è il 28 gennaio alle 15:00. Un appuntamento annullato in ritardo potrebbe " +
                    "essere addebitato.",
            ),
        )

    @Test
    fun whatComesOfBeingLateCallsNothingOff() =
        verify(
            shows(
                "Event 2027-01-28 14:30",
                "Your appointment is on 28 January at 14:30. Patients who arrive late may have their appointment " +
                    "cancelled.",
                "Your appointment is on 28 January at 14:30. Failure to confirm may result in your appointment " +
                    "being cancelled.",
                "Your appointment is on 28 January at 14:30. We may contact you to reschedule missed appointments.",
                "Your appointment is on 28 January at 14:30. We may have to cancel your appointment in an emergency.",
            ),
            shows(
                "Event 2027-01-28 14:00",
                "Ihr Termin ist am 28. Januar um 14 Uhr. Bei Verspätung kann der Termin eventuell nicht stattfinden.",
            ),
            shows(
                "Event 2027-01-28 10:30",
                "Votre rendez-vous est le 28 janvier à 10h30. En cas de retard, le rendez-vous pourrait être annulé.",
            ),
            shows(
                "Event 2027-01-28 15:00",
                "Il suo appuntamento è il 28 gennaio alle 15:00. In caso di ritardo l'appuntamento potrebbe essere " +
                    "annullato.",
            ),
        )

    @Test
    fun aChangeThatIsNotAllowedLeavesTheVisit() =
        verify(
            shows(
                "Event 2027-01-28 14:30",
                "Your appointment is on 28 January at 14:30. This appointment may not be rescheduled online.",
                "Your appointment is on 28 January at 14:30. It may not be possible to reschedule it.",
            ),
            shows(
                "Event 2027-01-28 10:30",
                "Votre rendez-vous est le 28 janvier à 10h30. Ce rendez-vous ne peut pas être annulé en ligne.",
            ),
            shows(
                "Event 2027-01-28 15:00",
                "Il suo appuntamento è il 28 gennaio alle 15:00. L'appuntamento non può essere annullato online.",
                "Il suo appuntamento è il 28 gennaio alle 15:00. Potrebbe non essere possibile spostare " +
                    "l'appuntamento.",
            ),
        )

    @Test
    fun whatGoesForAnyBookingLeavesThisOne() =
        verify(
            shows(
                "Event 2027-02-05 07:05",
                "Your flight is on 5 February 2027 at 07:05. The airline may cancel or change flights at any time.",
            ),
            shows(
                "Event 2027-01-29 19:00",
                "We look forward to seeing you at the party on Friday 29 January at 7pm. " +
                    "In bad weather the party may move indoors.",
            ),
            shows(
                "Event 2027-02-05 19:30",
                "Your table is booked for 5 February at 19:30. Moved your booking? It may take an hour to show.",
            ),
        )

    @Test
    fun nextMonthsBillReplacesNothing() =
        verify(
            shows(
                "Due 2027-01-29",
                "Please pay CHF 84.20 by 29 January. Next month you will receive a new invoice.",
            ),
            shows(
                "Due 2027-02-08",
                "Merci de régler la facture de 45 € avant le 8 février 2027. Vous recevrez une nouvelle facture " +
                    "le mois prochain.",
            ),
            shows(
                "Due 2027-02-10",
                "Die Rechnung über CHF 230.00 ist zahlbar bis 10.02.2027. Sie erhalten eine neue Rechnung im März.",
            ),
            shows(
                "Due 2027-02-10",
                "La fattura di 60 euro va pagata entro il 10 febbraio 2027. Riceverà una nuova fattura il mese " +
                    "prossimo.",
            ),
        )
}
