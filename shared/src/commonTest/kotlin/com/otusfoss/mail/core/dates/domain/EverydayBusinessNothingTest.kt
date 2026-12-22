package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Mails from companies that carry dates but ask the reader for nothing by then. */
class EverydayBusinessNothingTest {
    @Test
    fun claimsAndRefunds() =
        check(
            mail(
                "Your claim CL-5521",
                "We've received your claim. A decision is due within 10 working days, by 3 February 2027.",
            ),
            mail("Refund on its way", "We refunded £18.00 on 19 January. It should reach you by 26 January."),
            mail(
                "Ihre Rückerstattung",
                "Wir überweisen Ihnen CHF 45.20 bis spätestens 5. Februar auf Ihr Konto.",
            ),
            mail(
                "Votre remboursement",
                "Votre dossier est complet. Le remboursement de 120 € sera effectué avant le 12 février.",
            ),
            mail("Rimborso", "Il rimborso di 30 € sarà accreditato entro il 3 febbraio."),
            mail(
                "Claim update",
                "Claim date: 4 January 2027\nIncident date: 30 December 2026\nStatus: under review",
            ),
        )

    @Test
    fun jobs() =
        check(
            mail(
                "Your application",
                "Thank you for applying for the role. We will contact shortlisted candidates by 19 February.",
            ),
            mail("Stellenangebot", "Stellenantritt per 1. April oder nach Vereinbarung. Wir freuen uns."),
            mail(
                "New jobs for you",
                "Junior designer, Bristol. Closing date: 5 February 2027\nApply now on the portal.",
            ),
            mail(
                "Ihre Bewerbung",
                "Wir haben Ihre Unterlagen am 18. Januar erhalten und melden uns bis Ende Februar.",
            ),
            mail(
                "Offre d'emploi",
                "Poste à pourvoir dès le 1er mars. Candidatures acceptées jusqu'au 12 février.",
            ),
            mail(
                "Interview feedback",
                "It was good to meet you on 14 January. Unfortunately we are not taking it further.",
            ),
        )

    @Test
    fun orders() =
        check(
            mail(
                "Order 8812 confirmed",
                "Order date: 20 January 2027\nWe'll email you when your parcel is on its way.",
            ),
            mail("Ihre Bestellung", "Ihre Bestellung vom 19.01.2027 wurde heute versendet."),
            mail("Returns", "You have until 19 February to send back anything you don't want."),
            mail(
                "Commande expédiée",
                "Expédiée le 19 janvier. Livraison prévue entre le 22 et le 26 janvier.",
            ),
            mail("Back in stock", "The kettle you looked at will be back on 8 February."),
            mail(
                "Il tuo ordine",
                "Ordine del 18/01/2027 in preparazione. Riceverai un avviso alla spedizione.",
            ),
        )

    @Test
    fun offers() =
        check(
            mail("Winter sale", "Up to 50% off everything. Offer ends 31 January 2027."),
            mail("Last chance", "Order by 29 January to get free delivery on us."),
            mail("Nur diese Woche", "20% Rabatt auf alle Schuhe, gültig bis 24. Januar 2027."),
            mail("Early bird", "Book before 15 February and save £40 on summer courses."),
            mail("Soldes", "Profitez de -30 % jusqu'au 2 février avec le code HIVER."),
            mail("Offerta", "Abbonati entro il 31 gennaio e paghi solo 5 € al mese."),
            mail(
                "Your voucher",
                "Here's £10 to spend. Use it before it expires on 28 February 2027.",
            ),
        )

    @Test
    fun banks() =
        check(
            mail("Your statement is ready", "Statement date: 18 January 2027\nSee it in the app."),
            mail(
                "Changes to our terms",
                "Our new terms apply from 1 April 2027. You don't need to do anything.",
            ),
            mail(
                "Kontoauszug",
                "Kontostand per 31.12.2026: CHF 2'410.55. Den Auszug finden Sie im E-Banking.",
            ),
            mail(
                "Interest rate",
                "From 1 March your savings rate changes from 3.1% to 2.9%.",
            ),
            mail("Maintenance", "Online banking will be unavailable on 24 January from 01:00 to 05:00."),
            mail(
                "Votre carte",
                "Votre nouvelle carte arrivera avant le 30 janvier. L'ancienne expire le 28 février.",
            ),
        )

    @Test
    fun travelChanges() =
        check(
            mail(
                "Change to your flight",
                "Your flight on 12 February is now cancelled. We're sorry. A refund will follow.",
            ),
            mail(
                "Fahrplanänderung",
                "Wegen Bauarbeiten fallen vom 30. Januar bis 7. Februar Züge zwischen Aarau und Olten aus.",
            ),
            mail("Grève", "Trafic perturbé le 28 janvier. Vérifiez votre trajet avant de partir."),
            mail(
                "Booking cancelled",
                "Your booking for 6 February has been cancelled as requested. Nothing more to pay.",
            ),
        )

    /** Wordings close to ones that do give a date. */
    @Test
    fun closeToAskingAndBooking() =
        check(
            mail("Your energy account", "Amount due: £40.00 will be taken on 3 February."),
            mail("Your statement", "Your statement should be sent by 5 February."),
            mail("Conference", "You are booked to speak on 5 February."),
            mail("Ticket 4411 updated", "Date: 13 February 2027\nTime: 19:00\nStatus: open"),
            mail("Your next steps", "Your next payment will be taken on 1 February."),
        )
}
