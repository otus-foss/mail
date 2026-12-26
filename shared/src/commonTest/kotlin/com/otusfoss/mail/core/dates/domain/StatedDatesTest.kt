package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val VISIT = "Event 2027-01-29 19:00"

private class Base(
    val text: String,
    val expected: String,
)

private val ENGLISH_BILL = Base("Invoice 88213\nAmount due: £84.17\nDue date: 29 January 2027", DUE)
private val GERMAN_BILL = Base("Rechnung 88213\nRechnungsbetrag: CHF 84.15\nZahlbar bis: 29.01.2027", DUE)
private val FRENCH_BILL = Base("Facture 88213\nMontant à payer : 84,15 €\nÉchéance : 29/01/2027", DUE)
private val ITALIAN_BILL = Base("Fattura 88213\nImporto da pagare: 84,15 €\nScadenza: 29/01/2027", DUE)

private val ENGLISH_VISIT = Base("Your appointment is confirmed for Friday 29 January 2027 at 19:00.", VISIT)
private val GERMAN_VISIT = Base("Dein Termin ist bestätigt: Freitag, 29. Januar 2027 um 19:00 Uhr.", VISIT)
private val FRENCH_VISIT = Base("Votre rendez-vous est confirmé le 29 janvier 2027 à 19h00.", VISIT)
private val ITALIAN_VISIT = Base("Il tuo appuntamento è confermato per il 29 gennaio 2027 alle 19:00.", VISIT)

/** A date goes only when a sentence states why. Each line stands under a bill or a visit. */
class StatedDatesTest {
    private fun keeps(
        base: Base,
        vararg lines: String,
    ) = under(base, base.expected, lines)

    private fun takes(
        base: Base,
        vararg lines: String,
    ) = under(base, "", lines)

    private fun under(
        base: Base,
        expected: String,
        lines: Array<out String>,
    ) = check(*lines.map { DateCase(it, "${base.text}\n\n$it", expected) }.toTypedArray())

    @Test
    fun whatIsNotStatedKeepsTheBill() {
        keeps(
            ENGLISH_BILL,
            "Has invoice 88213 been paid by your housemate",
            "Kindly see to it that this invoice has been paid.",
            "Sleep easy once this invoice has been paid.",
            "Whoever pays by giro: this invoice has been paid if the slip is stamped.",
            "This invoice has been partly paid.",
        )
        keeps(
            GERMAN_BILL,
            "Wurde diese Rechnung schon bezahlt",
            "Schauen Sie bitte, dass diese Rechnung bezahlt ist.",
            "Sobald diese Rechnung bezahlt ist, schalten wir frei.",
            "Diese Rechnung ist noch nicht bezahlt.",
        )
        keeps(
            FRENCH_BILL,
            "Vérifiez que cette facture est réglée.",
            "Dès que cette facture est réglée, l'accès s'ouvre.",
            "Cette facture n'a pas été réglée.",
        )
        keeps(
            ITALIAN_BILL,
            "Controlli che questa fattura sia saldata.",
            "Appena questa fattura è pagata, riattiviamo il servizio.",
            "Questa fattura non è stata pagata.",
        )
    }

    @Test
    fun theSumThatIsOwedWasPaid() {
        takes(
            ENGLISH_BILL,
            "Our till shows that £84.17 was collected, sorry, was debited on the nose.",
            "We took £84.17 from the wallet you gave us.",
            "Your direct debit of £84.17 has been received.",
            "Your payment of £84.17 went through this morning.",
        )
        takes(
            GERMAN_BILL,
            "Den Betrag von CHF 84.15 haben wir heute früh erhalten.",
            "Wir haben CHF 84.15 erfolgreich von Ihrem Konto abgebucht.",
        )
        takes(FRENCH_BILL, "La somme de 84,15 € a été prélevée sur votre carte.")
        takes(ITALIAN_BILL, "Il pagamento di 84,15 € è andato a buon fine.")
    }

    @Test
    fun anotherSumOrAHabitKeepsTheBill() {
        keeps(
            ENGLISH_BILL,
            "Your payment of £62.00 has been received.",
            "Each month £84.17 is taken from your card.",
            "Your payment of £84.17 could not be processed.",
            "The £84.17 we took for your previous order has been refunded.",
            "We received your payment for invoice 88201, thank you.",
            "£84.17 was taken from your account twice by mistake and has been returned.",
            "A payment of £84.17 has been received for your other booking.",
        )
        keeps(
            GERMAN_BILL,
            "Der Betrag von CHF 84.15 wurde zurückgebucht.",
            "Jeweils am Monatsende wird CHF 84.15 abgebucht.",
            "Haben wir CHF 84.15 erhalten, senden wir die Quittung.",
        )
        keeps(FRENCH_BILL, "La somme de 84,15 € est prélevée chaque mois.")
        keeps(ITALIAN_BILL, "Il tuo pagamento di 84,15 € è stato rifiutato.")
    }

    @Test
    fun aPaymentThatNamesThisNumber() {
        takes(ENGLISH_BILL, "We have received your payment for invoice 88213, thank you.")
        takes(GERMAN_BILL, "Ihre Zahlung zu Rechnung 88213 ist bei uns eingegangen.")
        takes(FRENCH_BILL, "Nous avons bien reçu votre paiement pour la facture 88213.")
        takes(ITALIAN_BILL, "Abbiamo ricevuto il pagamento della fattura 88213.")
    }

    @Test
    fun nothingToPayUnderAPrintedDay() {
        val printed = Base("Your invoice is attached.\nDue date: 29 January 2027", DUE)
        takes(
            printed,
            "No payment is required, your credit covers it.",
            "Keine Zahlung erforderlich, das Guthaben reicht.",
            "We confirm receipt of your payment.",
            "Ihre Zahlung wurde verbucht. Besten Dank!",
            "Der Rechnungsbetrag ist bei uns eingegangen.",
            "Votre règlement a bien été enregistré.",
            "Abbiamo registrato il suo pagamento.",
            "You paid £84.12 to Hartwell Supplies.",
        )
    }

    @Test
    fun whatTheSenderDidToTheVisit() {
        takes(
            ENGLISH_VISIT,
            "We've cancelled the reservation as you wished.",
            "Friday's session is off.",
            "Status: Cancelled",
            "We are sorry, we have had to cancel your visit.",
        )
        takes(
            GERMAN_VISIT,
            "Wir haben deinen Termin wunschgemäss annulliert.",
            "Wir bestätigen die Annullierung Ihrer Buchung.",
            "Status: storniert",
        )
        takes(
            FRENCH_VISIT,
            "Comme convenu, nous avons annulé la réservation.",
            "Nous devons hélas annuler votre rendez-vous.",
            "La séance n'aura malheureusement pas lieu.",
            "Statut : annulée",
        )
        takes(
            ITALIAN_VISIT,
            "Come d'accordo, abbiamo annullato la prenotazione.",
            "Dobbiamo purtroppo annullare il tuo appuntamento.",
            "Stato: annullata",
        )
    }

    @Test
    fun whatWasCancelledBesideTheVisit() {
        keeps(
            ENGLISH_VISIT,
            "We have cancelled the late fee for your appointment.",
            "Auto check-in for your flight is off.",
            "Reminders for this booking are off.",
            "Your class is off to a great start this term.",
            "Direct debit status: Cancelled",
            "We confirm the cancellation policy for your booking.",
        )
        keeps(
            GERMAN_VISIT,
            "Wir haben die Stornogebühr für Ihre Buchung gestrichen.",
            "Wir haben unsere Praxis verschoben, Ihr Termin bleibt.",
        )
        keeps(
            FRENCH_VISIT,
            "Nous avons annulé la pénalité de retard pour votre rendez-vous.",
            "Nous avons déplacé la réception, votre rendez-vous est maintenu.",
        )
        keeps(ITALIAN_VISIT, "Abbiamo annullato la penale per il tuo appuntamento.")
    }

    @Test
    fun aStatusLineEndsAPlanOnlyInAMailAboutOne() =
        check(
            DateCase("plan", "Status: Cancelled\nRenewal date: 4 February 2027", "", "Your Trailhead subscription"),
            DateCase("expired", "Status: Expired\nRenewal date: 4 February 2027", "", "Your membership"),
            DateCase(
                "the reader's own words",
                "Du hast dein Filmkiste Abo gekündigt.\nVerlängerung am: 4. Februar 2027",
                "",
                "Dein Abo",
            ),
        )
}
