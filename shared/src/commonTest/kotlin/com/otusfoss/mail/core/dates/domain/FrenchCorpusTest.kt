package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** What stands under a bill, none of which may hide its due date or give another. */
private val STOCK =
    listOf(
        "Si vous avez déjà réglé ce montant, veuillez ne pas tenir compte de ce message.",
        "Nous vous remercions de votre dernier paiement.",
        "Tout retard de paiement entraîne des pénalités au taux légal.",
        "En cas de non-paiement, votre service pourra être suspendu.",
        "Les marchandises restent notre propriété jusqu'au paiement intégral.",
        "Toute contestation doit être formulée dans les 10 jours.",
        "Aucun escompte n'est accordé en cas de paiement anticipé.",
        "À partir du 1er avril 2027, nos tarifs changent.",
        "Cet e-mail a été envoyé le 20 janvier 2027.",
    ).joinToString("\n")

private fun bill(
    subject: String,
    body: String,
    expected: String,
): DateCase = mail(subject, "$body\n$STOCK", expected)

/** Whole short mails as French senders write them, all arriving on Wednesday 20 January 2027. */
class FrenchCorpusTest {
    @Test
    fun billsGiveTheirDueDate() =
        check(
            bill(
                "Votre facture d'électricité",
                "Bonjour,\nVotre facture de décembre est disponible.\nMontant : 84,60 €\n" +
                    "À payer avant le 19 février 2027.\nSi vous avez déjà payé, merci de ne pas tenir compte de ce message.",
                "Due 2027-02-19",
            ),
            bill(
                "Facture 2041",
                "Numéro de facture\n2041\nDate de facture\n20/01/2027\nDate d'échéance\n19/02/2027\nMontant\nCHF 1'200.00",
                "Due 2027-02-19",
            ),
            bill(
                "Rappel de paiement",
                "Sauf erreur de notre part, la facture du 05/12/2026 reste ouverte.\n" +
                    "Merci de procéder au paiement avant le 29/01/2027.",
                "Due 2027-01-29",
            ),
            bill(
                "Votre abonnement mobile",
                "Merci pour votre paiement du mois dernier. La prochaine facture de 39 € est à régler " +
                    "au plus tard le 3 février 2027.",
                "Due 2027-02-03",
            ),
            bill(
                "Cotisation 2027",
                "Chère membre, cher membre,\nRéglez votre cotisation de CHF 90 avant le 28/02/2027.",
                "Due 2027-02-28",
            ),
            bill(
                "Dossier d'inscription",
                "Merci de nous renvoyer le formulaire signé au plus tard le 29 janvier 2027.",
                "Due 2027-01-29",
            ),
            bill(
                "Appel d'offres",
                "Date limite de remise : 15 février 2027\nLe dossier complet est joint.",
                "Due 2027-02-15",
            ),
            bill(
                "Votre impôt",
                "Montant à payer : 420,00 €\nDate limite de paiement : 15/02/2027",
                "Due 2027-02-15",
            ),
            bill(
                "Loyer de février",
                "Bonjour à tous, le loyer est à payer au plus tard le 1er février 2027. Merci !",
                "Due 2027-02-01",
            ),
        )

    @Test
    fun plansAndTrialsGiveTheirDay() =
        check(
            mail(
                "Renouvellement de votre abonnement",
                "Votre abonnement Nuage sera automatiquement renouvelé le 3 février 2027 au prix de 99 €.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Votre abonnement",
                "Le 3 février 2027 votre abonnement se renouvelle pour un an.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Votre formule",
                "Prochain prélèvement : 01/02/2027\nMontant : 12,99 €\nFormule : abonnement Premium",
            ),
            mail(
                "Votre essai",
                "Votre essai gratuit se termine le 29 janvier 2027. Ensuite, l'abonnement coûte 8 € par mois.",
                "TrialEnd 2027-01-29",
            ),
            mail(
                "Bienvenue chez Fitly",
                "Votre période d'essai prendra fin le 3 février 2027.",
                "TrialEnd 2027-02-03",
            ),
        )

    @Test
    fun visitsGiveTheirDay() =
        check(
            mail(
                "Confirmation de rendez-vous",
                "Votre rendez-vous est confirmé le 29 janvier 2027 à 14h30. " +
                    "Pour annuler votre rendez-vous, appelez avant le 27 janvier 2027.",
                "Event 2027-01-29 14:30",
            ),
            mail(
                "Votre réservation",
                "Nous avons le plaisir de confirmer votre réservation pour le vendredi 29 janvier à 19h00.",
                "Event 2027-01-29 19:00",
            ),
            mail(
                "Rappel",
                "Votre rendez-vous du 5 février 2027 à 09h15 approche. Merci d'arriver cinq minutes en avance.",
                "Event 2027-02-05 09:15",
            ),
            mail(
                "Votre séjour",
                "Date d'arrivée\n12/02/2027\nDate de départ\n14/02/2027\nAnnulation gratuite jusqu'au 10/02/2027.",
            ),
            mail(
                "Cabinet Exemple",
                "Votre rendez-vous\n27 janvier 2027 à 11h00\n3 rue de l'Exemple",
                "Event 2027-01-27 11:00",
            ),
        )

    @Test
    fun ordersDeliveriesAndOffersGiveNothing() =
        check(
            mail(
                "Confirmation de commande 55812",
                "Merci pour votre commande du 20/01/2027.\nLivraison prévue le 26/01/2027.\n" +
                    "Vous pouvez retourner vos articles jusqu'au 25/02/2027.",
            ),
            mail(
                "Votre colis arrive",
                "Votre commande sera chez vous au plus tard le 29 janvier 2027.",
            ),
            mail(
                "Soldes : -30 %",
                "Commandez avant le 25 janvier 2027 et profitez de 30 % de remise.",
            ),
            mail(
                "Notre programme",
                "Le 5 février 2027, trois concerts. Réservez dès maintenant.",
                fromList = true,
            ),
            mail(
                "Votre candidature",
                "Merci pour votre candidature. Nous vous donnerons une réponse au plus tard le 29 janvier 2027.",
            ),
            mail(
                "Vos points fidélité",
                "Vos 1250 points expirent le 31 mars 2027.",
            ),
        )

    @Test
    fun noticesAndReceiptsGiveNothing() =
        check(
            mail(
                "Nos conditions changent",
                "Les nouvelles conditions s'appliquent à partir du 1er mars 2027. " +
                    "Vous pouvez résilier votre contrat avant le 1er mars 2027.",
            ),
            mail(
                "Maintenance",
                "Une maintenance est prévue le 24 janvier 2027 de 02h00 à 04h00.",
            ),
            mail(
                "Votre résiliation",
                "Nous confirmons la résiliation de votre abonnement. Il prendra fin le 28/02/2027.",
            ),
            mail(
                "Confirmation de paiement",
                "Payé le 19/01/2027 : 12,99 €. Date limite de paiement : 25/01/2027.",
            ),
            mail(
                "Facture 1021",
                "Facture émise le 20/01/2027, date limite de paiement : 30 jours.\nTotal : 500,00 €",
            ),
            mail(
                "Votre facture",
                "Votre facture du 20 janvier 2027 est payable à réception.",
            ),
            mail(
                "Annulation de votre rendez-vous",
                "Votre rendez-vous du 29 janvier 2027 a été annulé.",
            ),
            mail(
                "Votre contrat d'assurance",
                "Date d'effet : 01/02/2027\nDate d'échéance : 31/12/2027\nVos documents sont joints.",
            ),
            mail(
                "Annulation",
                "Si vous annulez avant le 5 mars 2027, vous n'aurez rien à payer.",
            ),
        )
}
