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
            "The show on 29 January 2027 is not going ahead.",
            "Your appointment can no longer take place.",
            "Night Ferry has been called off.",
        )

    @Test
    fun whatDoesNotTakePlaceInGerman() =
        off(
            "Ihr Termin kann leider nicht stattfinden.",
            "Das Konzert vom 29. Januar 2027 findet nicht statt.",
            "Ihr Flug am 29. Januar 2027 ist gestrichen.",
            "Der Flug wurde gestrichen.",
            "Der Kurs am Montag fällt aus.",
        )

    @Test
    fun whatDoesNotTakePlaceInFrenchAndItalian() =
        off(
            "Votre rendez-vous ne pourra pas avoir lieu.",
            "Le concert n'aura pas lieu.",
            "Votre vol du 29 janvier 2027 est supprimé.",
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
            "Das Konzert findet am 29. Januar nicht statt.",
        )

    @Test
    fun aCallOffOfAnotherDayKeepsTheVisit() =
        stands(
            "The show on 8 May 2027 is not going ahead.",
            "Your appointment on 19 January was cancelled at your request.",
            "Der ursprüngliche Termin vom 9. Februar wurde annulliert.",
            "La séance du 12 février est annulée.",
            "L'esame del 16 febbraio è stato annullato.",
        )

    @Test
    fun aCallOffOfAnotherMonthKeepsTheVisit() {
        stands(
            "The July day was called off for that reason.",
            "Der Kurs im Februar wurde abgesagt.",
            "La visite de décembre a été annulée.",
            "La lezione di marzo è stata annullata.",
        )
        off("The January day was called off.", "Der Termin im Januar wurde abgesagt.")
    }

    @Test
    fun theDayOfAnotherClauseIsNotTheOneCalledOff() =
        stands(
            "Our choir concert has been cancelled, but I'll still be round on 29 January.",
            "La partita è rinviata per neve, la tua lezione del 29 gennaio invece si fa.",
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

    @Test
    fun aSenderWhoCannotHaveTheReaderCallsItOff() =
        off(
            "Unfortunately Dr Hill has fallen ill, so please call us to arrange another day.",
            "Leider ist Frau Keller krank, wir müssen einen neuen Termin finden.",
            "Malheureusement nous devons convenir d'une autre date.",
            "Purtroppo dobbiamo fissare un'altra data.",
            "We are unable to honour this booking.",
            "Dr Ashby is off sick and we won't be able to see you.",
            "Leider können wir Sie an diesem Tag nicht behandeln.",
            "Nous ne pourrons pas vous recevoir.",
            "Purtroppo non potremo riceverla.",
            "There is no class.",
            "La lezione è saltata.",
            "You have cancelled your appointment.",
            "Sie haben Ihren Termin storniert.",
            "Vous avez annulé votre rendez-vous.",
            "Hai annullato la tua prenotazione.",
        )

    @Test
    fun smallPrintAboutAnotherDayOrAnotherThingKeepsIt() =
        stands(
            "Need another day? Call us.",
            "To arrange another day, call 044 000 00 00.",
            "Sorry, we can't answer by e-mail. To arrange another day, call us.",
            "Our jazz night was cancelled.",
            "Your e-mail address is not confirmed yet.",
            "There is no class fee for members.",
            "The deposit for a booking that has been cancelled late is not returned.",
            "Eine Reservierung, die storniert wurde, verfällt.",
        )

    @Test
    fun whatIsOnlySupposedKeepsIt() =
        stands(
            "In the event that your flight is cancelled, we will rebook you.",
            "Provided your flight has been cancelled by us, you get a refund.",
            "Should your class be cancelled, we tell you.",
            "Were the show to be cancelled, you get your money back.",
            "In case of a cancelled flight, ask at the desk.",
            "Im Falle, dass Ihr Flug annulliert wird, buchen wir um.",
            "Falls Ihr Termin abgesagt wird, melden wir uns.",
            "Dans le cas où votre vol est annulé, nous vous informons.",
            "Au cas où le spectacle est annulé, vous êtes remboursé.",
            "En cas de vol annulé, adressez-vous au guichet.",
            "Nel caso in cui il volo sia annullato, sarà avvisato.",
            "Qualora il concerto venga annullato, sarà rimborsato.",
            "Se il volo è annullato, sarà avvisato.",
        )

    @Test
    fun whatMayBeCancelledAFeeAndARuledOutHourKeepTheVisit() {
        stands(
            "The late fee for your appointment has been cancelled.",
            "Die Gebühr für Ihren Termin wurde storniert.",
            "Your stay is confirmed. We can't see you before noon.",
        )
        check(
            mail(
                "Ihre Buchung",
                "Ihre Buchung ist bestätigt und kann bis 18 Uhr am Anreisetag kostenlos storniert werden.\n" +
                    "Anreise: 12. März 2027",
                "Event 2027-03-12",
            ),
            mail(
                "Ihr Termin",
                "Ihr Termin ist am 4. Februar 2027 um 10:30 Uhr und kann online verschoben werden.",
                "Event 2027-02-04 10:30",
            ),
        )
        off("Abbiamo annullato l'appuntamento.", "Der Termin wird, weil er nicht kommen kann, abgesagt.")
    }

    @Test
    fun aCancelledStayGoesWithItsCheckOut() =
        check(
            mail(
                "Your booking",
                "Your stay on 12 March 2027 has been cancelled.\n\n" +
                    "Check-in: 12 March 2027\nCheck-out: 15 March 2027",
            ),
        )

    @Test
    fun onlyAStatedRebookingKeepsTheCancelledDeparture() {
        val flight = "Your flight is on 12 March 2027 at 09:00.\nWe have cancelled your flight."
        check(mail("Your flight", "$flight\nIf you have rebooked, ignore this notice."))
    }

    @Test
    fun aFeeForMissedVisitsCallsNothingOff() =
        stands(
            "Versäumte Termine müssen wir leider verrechnen. Gerne finden wir einen anderen Termin für Sie.",
            "Unfortunately, missed appointments are charged. Please call us to reschedule.",
            "Malheureusement, les absences sont facturées. Une autre date peut être choisie en ligne.",
        )
}
