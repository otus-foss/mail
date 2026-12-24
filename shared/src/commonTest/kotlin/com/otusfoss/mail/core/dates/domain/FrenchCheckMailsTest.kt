package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** French mails that an outside check read wrongly or missed. */
class FrenchCheckMailsTest {
    @Test
    fun mailsThatWereMissed() =
        check(
            tuesday(
                "trial",
                """
                Bonjour Hugo,

                Votre période d'essai gratuite de Planwise se termine le 19 janvier 2027.

                Ensuite, vous serez facturé 9,00 € par mois. Vous pouvez annuler à tout moment avant cette date.

                L'équipe Planwise
                """.trimIndent(),
                "TrialEnd 2027-01-19",
                subject = "Votre essai gratuit se termine bientôt",
            ),
            tuesday(
                "train",
                """
                Bonjour Hugo,

                Votre commande est confirmée. Bon voyage !

                Référence de dossier : TQX8LM

                ALLER : samedi 6 février 2027
                08h58 Paris Gare de Lyon
                10h56 Lyon Part-Dieu
                Voiture 7, place 52

                Votre e-billet est disponible dans l'application.

                Trains Exemple
                """.trimIndent(),
                "Event 2027-02-06",
                subject = "Confirmation de votre voyage Paris - Lyon",
            ),
            tuesday(
                "concert",
                """
                Bonjour Camille,

                Merci pour votre commande n° 220-1883. Vos billets sont en pièce jointe.

                Les Lanternes
                Samedi 20 mars 2027 à 20h00
                Salle Exemple, Nantes
                2 places en fosse

                Les billets ne sont ni repris ni échangés.

                Billetterie Exemple
                """.trimIndent(),
                "Event 2027-03-20 20:00",
                subject = "Vos billets pour Les Lanternes",
            ),
            tuesday(
                "tax",
                """
                Madame, Monsieur,

                Votre déclaration d'impôt 2026 doit être déposée d'ici au 15 mars 2027.

                Vous pouvez la remplir en ligne ou demander un délai sur notre site.

                Administration cantonale des impôts, Canton d'Exemple
                """.trimIndent(),
                "Due 2027-03-15",
                subject = "Votre déclaration d'impôt 2026",
            ),
            tuesday(
                "technician",
                """
                Bonjour Madame Morel,

                Notre technicien passera chez vous le mardi 26 janvier 2027 entre 8h et 12h pour installer votre fibre.

                La présence d'un adulte est nécessaire.

                Fibre Exemple
                """.trimIndent(),
                "Event 2027-01-26 08:00 240m",
                subject = "Votre rendez-vous d'installation",
            ),
        )
}
