package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

class FrenchMailsTest {
    @Test
    fun aCardStatement() =
        check(
            DateCase(
                "relevé de carte",
                """
                Bonjour Madame Rochat,

                Votre relevé de carte du mois de décembre est disponible.

                Période                 01.12.2026 - 31.12.2026
                Solde dû                CHF 1'245.30
                Montant minimal         CHF 100.00
                Date d'échéance         29.01.2027

                Merci de verser le montant au plus tard le 29 janvier 2027. Des intérêts de 12 % seront
                facturés sur tout solde impayé. Si vous avez déjà effectué le paiement, veuillez ignorer
                ce message.

                Cordialement,
                Banque du Lac

                Banque du Lac SA, rue de l'Exemple 9, 1000 Lausanne. Conditions générales du 01.07.2025.
                """.trimIndent(),
                "Due 2027-01-29",
                subject = "Votre relevé de décembre",
            ),
        )

    @Test
    fun aDentistReminder() =
        check(
            DateCase(
                "rappel du dentiste",
                """
                Bonjour Julien,

                Nous vous rappelons votre rendez-vous au cabinet le vendredi 29 janvier 2027 à 9h15.
                Merci d'arriver dix minutes à l'avance.

                En cas d'empêchement, veuillez annuler au moins 24 heures à l'avance au 021 555 01 23.

                Cabinet dentaire des Tilleuls
                Dernier contrôle : 14.07.2026
                """.trimIndent(),
                "Event 2027-01-29 09:15",
                subject = "Rappel de votre rendez-vous",
            ),
        )

    @Test
    fun aReceiptForAPaidBill() =
        check(
            DateCase(
                "reçu",
                """
                Bonjour,

                Nous avons bien reçu votre paiement de CHF 58.00. Votre facture du 4 janvier 2027 a été
                payée le 18 janvier 2027.

                Facture           F-2027-0012
                Date limite       29.01.2027
                Statut            Payée

                Merci de votre confiance.
                Régie des Eaux, service clients. Prochaine facture en avril.
                """.trimIndent(),
                subject = "Confirmation de paiement",
            ),
        )
}
