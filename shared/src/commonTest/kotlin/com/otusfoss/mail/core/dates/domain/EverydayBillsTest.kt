package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Ordinary bills, reminders and requests in four languages. */
class EverydayBillsTest {
    @Test
    fun englishBills() =
        check(
            mail(
                "Your water bill",
                "Your bill for £48.20 is ready.\nPlease pay by 12 February 2027.",
                "Due 2027-02-12",
            ),
            mail(
                "Invoice INV-204",
                "Invoice date: 18 January 2027\nDue date: 1 February 2027\nTotal: £360.00",
                "Due 2027-02-01",
            ),
            mail(
                "Council tax",
                "Your first instalment of £142 is due on 5 February.",
                "Due 2027-02-05",
            ),
            mail(
                "Reminder: invoice overdue soon",
                "Just a nudge that invoice 77 for the garden work falls due on Friday 29 January.",
                "Due 2027-01-29",
            ),
            mail(
                "Parking charge notice",
                "Charge: £35.00\nPay no later than 3 February 2027 to avoid the higher amount.",
                "Due 2027-02-03",
            ),
            mail(
                "Permission slip",
                "Please return the signed form to the office by 28 January.",
                "Due 2027-01-28",
            ),
            mail(
                "Your tax return",
                "Your return must be filed by 31 January 2027.",
                "Due 2027-01-31",
            ),
        )

    @Test
    fun germanBills() =
        check(
            mail(
                "Rechnung Nr. 5512",
                "Vielen Dank für Ihren Auftrag. Bitte begleichen Sie den Betrag bis zum 19.02.2027.",
                "Due 2027-02-19",
            ),
            mail(
                "Ihre Krankenkasse",
                "Prämie Februar: CHF 402.30\nZahlbar bis: 01.02.2027",
                "Due 2027-02-01",
            ),
            mail(
                "2. Mahnung",
                "Trotz unserer Erinnerung ist der Betrag noch offen. Wir erwarten Ihre Zahlung " +
                    "bis spätestens 29. Januar 2027.",
                "Due 2027-01-29",
            ),
            mail(
                "Anmeldung Skilager",
                "Bitte schicken Sie uns den Anmeldetalon bis am 5. Februar zurück.",
                "Due 2027-02-05",
            ),
            mail(
                "Strom Akonto",
                "Rechnungsbetrag CHF 120.00\nFälligkeitsdatum 15.02.2027",
                "Due 2027-02-15",
            ),
            mail(
                "Steuerrechnung",
                "Die erste Rate ist am 26. Februar 2027 zur Zahlung fällig.",
                "Due 2027-02-26",
            ),
        )

    @Test
    fun frenchBills() =
        check(
            mail(
                "Votre facture d'électricité",
                "Montant : 74,30 €\nDate limite de paiement : 10 février 2027",
                "Due 2027-02-10",
            ),
            mail(
                "Facture 2027-014",
                "Merci de régler cette facture avant le 19 février 2027.",
                "Due 2027-02-19",
            ),
            mail(
                "Rappel",
                "Sauf erreur de notre part, votre cotisation reste impayée. " +
                    "Veuillez la régler d'ici au 29 janvier.",
                "Due 2027-01-29",
            ),
            mail(
                "Inscription cantine",
                "Veuillez retourner le formulaire signé au plus tard le 3 février.",
                "Due 2027-02-03",
            ),
            mail(
                "Impôts",
                "Le solde de votre impôt est à payer au plus tard le 15 février 2027.",
                "Due 2027-02-15",
            ),
            mail(
                "Loyer",
                "Bonjour, le loyer de février est dû le 1er février.",
                "Due 2027-02-01",
            ),
        )

    @Test
    fun italianBills() =
        check(
            mail(
                "La tua bolletta",
                "Importo: 58,40 €\nScadenza: 16 febbraio 2027",
                "Due 2027-02-16",
            ),
            mail(
                "Fattura n. 88",
                "La preghiamo di saldare la fattura entro il 19 febbraio 2027.",
                "Due 2027-02-19",
            ),
            mail(
                "Sollecito di pagamento",
                "Il pagamento della rata risulta ancora aperto. La invitiamo a provvedere " +
                    "entro il 29 gennaio.",
                "Due 2027-01-29",
            ),
            mail(
                "Iscrizione gita",
                "Vi chiediamo di restituire il modulo firmato entro venerdì 29 gennaio.",
                "Due 2027-01-29",
            ),
            mail(
                "Condominio",
                "La seconda rata delle spese condominiali scade il 28 febbraio 2027.",
                "Due 2027-02-28",
            ),
            mail(
                "Quota associativa",
                "Ricordati di versare la quota di 40 € entro il 5 febbraio.",
                "Due 2027-02-05",
            ),
        )

    @Test
    fun askedWithAQuestion() =
        check(
            mail(
                "Membership fee",
                "Hi, the club fee is £60 this year. Can you transfer it by 15 February please?",
                "Due 2027-02-15",
            ),
            mail(
                "Offene Rechnung",
                "Kannst du mir die 45 Franken bis Freitag, 29. Januar, überweisen? Danke!",
                "Due 2027-01-29",
            ),
        )

    /** A day repeated after ", also am" is not led to. */
    @Test
    fun dayRepeatedAfterAComma() =
        check(
            mail(
                "Vereinsbeitrag",
                "Hoi zäme, der Beitrag von 80 Franken ist bis Ende Monat fällig, also am 31.01.2027.",
            ),
        )
}
