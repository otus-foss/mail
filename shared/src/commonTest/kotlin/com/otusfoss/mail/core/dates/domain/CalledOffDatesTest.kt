package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val VISIT = "Your appointment is on 29 January."
private const val VISITED = "Event 2027-01-29"

/** A visit is silenced by words for what happened, when they are about this one. */
class CalledOffDatesTest {
    private fun off(vararg sentences: String) = check(*sentences.map { DateCase(it, "$VISIT $it") }.toTypedArray())

    private fun stands(vararg sentences: String) =
        check(*sentences.map { DateCase(it, "$VISIT $it", VISITED) }.toTypedArray())

    @Test
    fun whatDoesNotTakePlaceInEnglish() =
        off(
            "Your appointment can't go ahead.",
            "It's your visit that won't go ahead.",
            "Your appointment won't take place.",
            "Your appointment will not take place.",
            "The show on 8 May 2027 is not going ahead.",
            "Your appointment can no longer take place.",
            "Night Ferry has been called off.",
        )

    @Test
    fun whatDoesNotTakePlaceInGerman() =
        off(
            "Ihr Termin kann leider nicht stattfinden.",
            "Das Konzert vom 8. Mai 2027 findet nicht statt.",
            "Ihr Flug am 19. Februar 2027 ist gestrichen.",
            "Der Flug wurde gestrichen.",
            "Der Kurs am Montag fällt aus.",
        )

    @Test
    fun whatDoesNotTakePlaceInFrenchAndItalian() =
        off(
            "Votre rendez-vous ne pourra pas avoir lieu.",
            "Le concert n'aura pas lieu.",
            "Votre vol du 19 février 2027 est supprimé.",
            "Il suo appuntamento non potrà avere luogo.",
            "Lo spettacolo non si terrà.",
            "Il tuo volo è stato soppresso.",
            "Il suo appuntamento alle 10:00 è stato annullato.",
        )

    @Test
    fun anAdverbOrADayInTheMiddle() =
        off(
            "Votre réservation a bien été annulée.",
            "Vos places ont malheureusement été annulées.",
            "La tua prenotazione è stata regolarmente annullata.",
            "Ihr Termin wurde vom 27. Januar auf den 5. Februar verschoben.",
            "Das Konzert findet am 9. Mai nicht statt.",
        )

    @Test
    fun aDelayLeavesTheDay() =
        stands(
            "Your flight is delayed.",
            "Ihr Zug hat Verspätung.",
            "Votre vol est retardé.",
            "Il tuo volo è in ritardo.",
        )

    @Test
    fun smallPrintCallsNothingOff() =
        stands(
            "You're protected when your trip is cancelled or delayed.",
            "Tickets are refunded only when the event is cancelled.",
            "No refunds except where a show is cancelled by the promoter.",
            "We only refund tickets when a show is cancelled or postponed.",
            "A fee applies where an appointment is cancelled late.",
            "Missed appointments, or one that is cancelled late, cost CHF 80.",
            "A booking that is cancelled after 30 March is charged in full.",
            "Every appointment that was cancelled late is charged.",
            "All appointments are cancelled without payment.",
            "Unpaid reservations are cancelled automatically.",
            "A table is cancelled if nobody comes.",
            "Ein Termin, der zu spät abgesagt wird, ist kostenpflichtig.",
            "Wann immer eine Veranstaltung ausfällt, erhalten Sie den Betrag zurück.",
            "Jede Reservierung, die storniert wird, kostet.",
            "Toute réservation est annulée sans paiement sous 24 heures.",
            "Lorsque le spectacle est annulé, le billet est remboursé.",
            "Quando lo spettacolo è annullato, il biglietto è rimborsato.",
            "Ogni prenotazione annullata costa.",
        )

    @Test
    fun aPolicyInTheSubjectCallsNothingOff() =
        check(
            DateCase("policy", VISIT, VISITED, "Appointment confirmed - please read our cancellation policy"),
            DateCase("insurance", VISIT, VISITED, "Your trip: add cancellation insurance"),
            DateCase("if", VISIT, VISITED, "What happens if your show is cancelled"),
            DateCase("news", VISIT, "", "Cancelled: your appointment"),
        )
}
