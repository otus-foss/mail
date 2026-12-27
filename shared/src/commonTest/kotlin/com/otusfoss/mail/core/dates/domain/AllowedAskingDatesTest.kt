package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** "by" and its kin give a deadline only in a known form of asking. */
class AllowedAskingDatesTest {
    @Test
    fun someoneElsesPromise() =
        check(
            DateCase("aim", "We aim to settle your claim by 5 February 2027."),
            DateCase("submit", "We'll submit your application by 29 January."),
            DateCase("transfer", "Your number will transfer by 29 January."),
            DateCase("I'll pay", "I'll pay you by 31 January 2027."),
            DateCase("I will", "I will transfer the money by 29 January."),
            DateCase("minutes", "Ana to submit the revised figures by 26 January 2027."),
            DateCase("Kaution", "Wir werden Ihre Kaution bis 05.02.2027 überweisen."),
            DateCase("Versicherung", "Die Versicherung wird den Schaden bis 29.01.2027 bezahlen."),
            DateCase("wir bezahlen", "Wir bezahlen Ihre Rechnung bis zum 12.02.2027."),
            DateCase("ich zahle", "Ich zahle dir das Geld bis 31. Januar 2027 zurück."),
            DateCase("überweise ich", "Sobald es da ist, überweise ich dir bis 31. Januar."),
            DateCase("Guthaben", "Ihr Guthaben von 45 € zahlen wir bis 29.01.2027 aus."),
            DateCase("Meier", "Meier reicht das Budget bis 29.01.2027 ein."),
            DateCase("nous", "Nous allons régler votre facture avant le 12 février 2027."),
            DateCase("propriétaire", "Le propriétaire doit vous verser la caution avant le 29/01/2027."),
            DateCase("provvederemo", "Provvederemo a pagare la fattura entro il 29/01/2027."),
            DateCase("proprietario", "Il proprietario deve restituire la cauzione entro il 29/01/2027."),
            DateCase("we'll pay by", "We'll pay by 29 January."),
            DateCase("our payment", "We will make the payment by 29 January."),
            DateCase("landlord", "The invoice must be paid by the landlord by 29 January."),
            DateCase("Vermieter", "Die Rechnung muss vom Vermieter bis 29.01.2027 bezahlt werden."),
            DateCase("bailleur", "La facture doit être réglée par le bailleur avant le 29/01/2027."),
        )

    @Test
    fun theReadersOwnWayOfPayingIsNoOtherPayer() =
        check(
            DateCase("by you", "The invoice must be paid by you by 29 January.", DUE),
            DateCase("by transfer", "The invoice must be paid by bank transfer by 29 January.", DUE),
        )

    @Test
    fun whatMayFollowLeavesTheDeadline() =
        check(
            DateCase("or we may", "You must pay £152.00 by 29 January 2027 or we may take further action.", DUE),
            DateCase("and can be", "Your payment of £42.00 is due on 29 January and can be made online.", DUE),
            DateCase("und kann", "Ihre Rechnung ist am 29.01.2027 fällig und kann per eBill bezahlt werden.", DUE),
            DateCase("ou peut", "Merci de régler 84 € avant le 29/01/2027 ou votre ligne peut être suspendue.", DUE),
            DateCase("e può", "La fattura di 84 € scade il 29/01/2027 e può essere pagata online.", DUE),
        )

    @Test
    fun plainWaysOfAsking() =
        check(
            DateCase("on or before", "Your invoice must be paid on or before 29 January.", DUE),
            DateCase("made by", "Payment must be made by 29 January.", DUE),
            DateCase("make", "Please make your payment by 29 January.", DUE),
            DateCase("required", "Payment is required by 29 January.", DUE),
            DateCase("arrange", "Please arrange payment no later than 29 January.", DUE),
            DateCase("muss", "Der Betrag muss bis 29.01.2027 bezahlt werden.", DUE),
            DateCase("wir bitten", "Wir bitten um Überweisung bis 29.01.2027.", DUE),
            DateCase("Fälligkeitstermin", "Fälligkeitstermin: 29.01.2027", DUE),
            DateCase("règlement", "Merci d'effectuer votre règlement avant le 29/01/2027.", DUE),
            DateCase("paiement", "Veuillez effectuer le paiement avant le 29/01/2027.", DUE),
            DateCase("réglée", "La facture doit être réglée avant le 29/01/2027.", DUE),
            DateCase("versée", "La cotisation doit être versée avant le 29/01/2027.", DUE),
            DateCase("parvenir", "Votre paiement doit nous parvenir au plus tard le 29/01/2027.", DUE),
            DateCase("va saldata", "La fattura va saldata entro il 29/01/2027.", DUE),
            DateCase("effettuato", "Il pagamento deve essere effettuato entro il 29/01/2027.", DUE),
            DateCase("you must", "You must send it back by 29 January.", DUE),
            DateCase("müssen Sie", "Die Unterlagen müssen Sie bis 29.01.2027 einreichen.", DUE),
            DateCase("devi", "Devi pagare entro il 29/01/2027.", DUE),
        )

    @Test
    fun politeWordsAreNoCondition() =
        check(
            DateCase("si prega versare", "Si prega di versare l'importo entro il 29/01/2027.", DUE),
            DateCase("si prega restituire", "Si prega di restituire il modulo entro il 29/01/2027.", DUE),
            DateCase("s'il vous plaît", "S'il vous plaît, veuillez régler la facture avant le 29/01/2027.", DUE),
        )

    @Test
    fun questionsAsk() =
        check(
            DateCase("could you", "Hi, could you send me the signed form by 29 January?", DUE),
            DateCase("können Sie", "Können Sie uns das Formular bis 29.01.2027 zurücksenden?", DUE),
            DateCase("pouvez-vous", "Pouvez-vous régler la facture avant le 29/01/2027 ?", DUE),
            DateCase("peux-tu", "Peux-tu renvoyer le formulaire avant le 29/01/2027 ?", DUE),
            DateCase("potresti", "Potresti versare la quota entro il 29/01/2027?", DUE),
            DateCase("no act", "Can you come by 29 January?"),
            DateCase("Can I", "Can I pay by 29 January?"),
            DateCase("can we", "Can we send you the money by 29 January?"),
            DateCase("that", "Can you confirm that they pay by 29 January?"),
            DateCase("dass", "Können Sie bestätigen, dass Sie bis 29.01.2027 überweisen?"),
            DateCase("stated", "Puoi pagare entro il 29/01/2027."),
            DateCase("condition", "Can you tell us if we should pay by 29 January?"),
            DateCase("cancelling", "Can you confirm the cancellation by 29 January?"),
        )

    @Test
    fun canSilencesOnlyWhatItGoverns() =
        check(
            DateCase("so that", "Please reply by 29 January so that I can book the restaurant.", DUE),
            DateCase("so we", "Please RSVP by 29 January so we can plan the food.", DUE),
            DateCase("you can use", "Your rent is due on 29 January, you can use the app.", DUE),
            DateCase("damit", "Rückmeldung bis 29.01.2027, damit wir planen können.", DUE),
            DateCase("can return", "You can return it by 29 January."),
            DateCase("can pay", "You can pay the amount due by 29 January."),
            DateCase("können", "Sie können die Unterlagen bis 29.01.2027 zurücksenden."),
        )
}
