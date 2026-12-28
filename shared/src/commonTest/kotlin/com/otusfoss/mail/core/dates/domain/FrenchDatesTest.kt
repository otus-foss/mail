package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"
private const val RENEWAL = "Renewal 2027-02-03"
private const val TRIAL = "TrialEnd 2027-02-01"

class FrenchDatesTest {
    @Test
    fun dueDates() =
        check(
            DateCase("à payer avant le", "À payer avant le 29 janvier 2027", DUE),
            DateCase("à payer au plus tard le", "Montant à payer au plus tard le 29.01.2027.", DUE),
            DateCase("à payer jusqu'au", "À payer jusqu’au 29 janvier.", DUE),
            DateCase("à régler avant le", "Facture à régler avant le vendredi 29 janvier.", DUE),
            DateCase("payable jusqu'au", "Payable jusqu'au 29/01/2027", DUE),
            DateCase("exigible le", "Le solde est exigible le 29 janv. 2027", DUE),
            DateCase("au plus tard le", "Au plus tard le 29 janvier", DUE),
            DateCase("date d'échéance", "Date d'échéance : 29/01/2027", DUE, subject = "Votre facture"),
            DateCase("échéance as a label", "Échéance : 29 janvier 2027", DUE, subject = "Votre facture"),
            DateCase("échéance at the start", "Echeance le 29.01.2027", DUE, subject = "Votre facture"),
            DateCase("date limite", "La date limite est le 29 janvier.", DUE),
            DateCase("date limite de paiement", "Date limite de paiement: 29 janvier 2027", DUE),
            DateCase("date limite after", "Le 29 janvier est la date limite.", DUE),
            DateCase("délai de paiement", "Délai de paiement : au 29.01.2027", DUE),
            DateCase("a verb and avant le", "Merci de régler la somme de 45 € avant le 29 janvier 2027.", DUE),
            DateCase("a verb after", "Avant le 29 janvier, veuillez retourner le formulaire.", DUE),
            DateCase("a label over its date", "Date limite\n29 janvier 2027", DUE),
            DateCase("1er", "Date limite : 1er février 2027", "Due 2027-02-01"),
            DateCase("short weekday", "Date limite : mar. 02/03/2027", "Due 2027-03-02"),
            DateCase(
                "a conditional paid",
                "Échéance: 29.01. Si vous avez déjà payé, ignorez ce message.",
                DUE,
                subject = "Votre facture",
            ),
            DateCase("unpaid", "Facture impayée. À payer avant le 29.01.2027.", DUE),
        )

    @Test
    fun renewalsTrialsAndEvents() =
        check(
            DateCase("se renouvelle le", "Votre abonnement se renouvelle le 3 février.", RENEWAL),
            DateCase("automatiquement", "Votre forfait se renouvellera automatiquement le 3 février.", RENEWAL),
            DateCase("sera renouvelé", "Votre contrat sera automatiquement renouvelé le 03.02.2027.", RENEWAL),
            DateCase(
                "prochain prélèvement",
                "Formule Plus\nProchain prélèvement : 03.02.2027",
                RENEWAL,
                "Votre formule",
            ),
            DateCase("date de renouvellement", "Adhésion\nDate de renouvellement: 3 février 2027", RENEWAL),
            DateCase("date first", "Le 3 février, votre abonnement sera renouvelé.", RENEWAL),
            DateCase("essai gratuit", "Votre essai gratuit se termine le 1er février.", TRIAL),
            DateCase("période d'essai", "La période d’essai prendra fin le 1 février 2027.", TRIAL),
            DateCase("fin de l'essai", "Fin de l'essai : 01.02.2027", TRIAL),
            DateCase("date first", "Le 1er février, votre essai gratuit se termine.", TRIAL),
            DateCase(
                "votre rendez-vous",
                "Votre rendez-vous avec le Dr Morel le 29 janvier à 14h30.",
                "Event 2027-01-29 14:30",
            ),
            DateCase("rendez-vous colon", "Rendez-vous : vendredi 29 janvier à 14 h 30", "Event 2027-01-29 14:30"),
            DateCase("confirmé", "Votre rendez-vous est confirmé le 29 janvier.", "Event 2027-01-29"),
            DateCase(
                "réservation pour le",
                "Votre réservation pour le 29 janvier, de 19h à 21h.",
                "Event 2027-01-29 19:00 120m",
            ),
            DateCase("date de départ", "Date de départ : 12 mars 2027", "Event 2027-03-12"),
        )

    @Test
    fun nothing() =
        check(
            DateCase("no phrase", "Nous nous verrons le 29 janvier 2027."),
            DateCase("valable jusqu'au", "Billet valable jusqu'au 29 janvier 2027."),
            DateCase("jusqu'au alone", "Fermé jusqu'au 29 janvier."),
            DateCase("avant le without a verb", "Arrivez avant le 29 janvier."),
            DateCase("a label in a sentence", "Voyez à l'échéance 29 janvier."),
            DateCase("soldes", "Soldes: à payer avant le 29 janvier."),
            DateCase("remise", "Remise de 10 % au plus tard le 29 janvier."),
            DateCase("a delivery", "Votre colis arrivera au plus tard le 29 janvier."),
            DateCase("two readings", "Date limite : 02/03/2027"),
            DateCase("wrong weekday", "Date limite : lundi 29 janvier 2027"),
            DateCase("two different", "Échéance : 29/01/2027\nDate limite : 05/02/2027"),
            DateCase("yearless and past", "Date limite : 5 janvier"),
            DateCase("paid", "Facture payée. Échéance : 29/01/2027. Merci pour votre paiement."),
            DateCase("was paid", "Votre facture a été payée. Date limite : 29/01/2027"),
            DateCase("a refund", "Remboursement au plus tard le 29 janvier."),
            DateCase("cancelled plan", "Votre abonnement a été résilié. Prochain paiement : 3 février."),
            DateCase("will not renew", "Votre abonnement ne sera pas renouvelé. Date de renouvellement : 3 février"),
            DateCase("cancelled visit", "Votre rendez-vous du 29 janvier a été annulé."),
            DateCase("cancelled subject", "Votre rendez-vous le 29 janvier", subject = "Rendez-vous annulé"),
            DateCase("a renewal of nothing", "Prochain paiement : 3 février"),
            DateCase("a list", "Votre rendez-vous le 29 janvier", fromList = true),
        )

    @Test
    fun anInsuranceBillBesideItsAmountKeepsItsDay() =
        check(
            mail(
                "Avis d'échéance - Assurance auto",
                "Montant à régler : 312,00 €\nÉchéance : 29/01/2027",
                "Due 2027-01-29",
            ),
            mail("Assurance auto", "Police n° 4471\nÉchéance : 29/01/2027"),
            mail("Votre contrat d'assurance", "Montant à régler : 312,00 €\nÉchéance : 29/01/2027"),
        )
}
