package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

/** Subscriptions that go on and trials that end. */
class EverydayPlansTest {
    @Test
    fun renewals() =
        check(
            mail(
                "Your plan renews soon",
                "Your annual plan renews on 3 February 2027 for £59.99.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Domain renewal",
                "example.org will auto-renew on 14 February 2027. Manage it in your account.",
                "Renewal 2027-02-14",
            ),
            mail(
                "Your membership",
                "Membership: Gold\nRenewal date: 1 March 2027\nPrice: £24.00",
                "Renewal 2027-03-01",
            ),
            mail(
                "Ihr Abo",
                "Ihr Jahresabo verlängert sich am 10. Februar 2027 automatisch um ein Jahr.",
                "Renewal 2027-02-10",
            ),
            mail(
                "Votre abonnement",
                "Votre abonnement sera renouvelé automatiquement le 12 février 2027.",
                "Renewal 2027-02-12",
            ),
            mail(
                "Prochain prélèvement",
                "Formule Famille : le prochain paiement de 15,99 € aura lieu le 3 février.",
                "Renewal 2027-02-03",
            ),
            mail(
                "Il tuo abbonamento",
                "Il tuo abbonamento si rinnova automaticamente il 19 febbraio 2027.",
                "Renewal 2027-02-19",
            ),
            mail(
                "Rinnovo",
                "Piano Premium\nProssimo addebito: 2 febbraio 2027\nImporto: 7,99 €",
                "Renewal 2027-02-02",
            ),
        )

    @Test
    fun trials() =
        check(
            mail(
                "Your free trial",
                "Your free trial ends on 27 January. After that you'll pay £8 a month.",
                "TrialEnd 2027-01-27",
            ),
            mail(
                "Welcome to Pro",
                "You're on a 14-day free trial.\nTrial ends: 3 February 2027",
                "TrialEnd 2027-02-03",
            ),
            mail(
                "Probeabo",
                "Ihr kostenloser Testzeitraum endet am 28. Januar 2027.",
                "TrialEnd 2027-01-28",
            ),
            mail(
                "Essai gratuit",
                "Votre période d'essai gratuite se termine le 4 février.",
                "TrialEnd 2027-02-04",
            ),
            mail(
                "Prova gratuita",
                "La tua prova gratuita termina il 26 gennaio 2027.",
                "TrialEnd 2027-01-26",
            ),
            mail(
                "3 days left",
                "Heads up: your trial of Notekeeper expires on 23 January.",
                "TrialEnd 2027-01-23",
            ),
        )

    /** A charge needs a word for a subscription, and "Tarif" counts only beside it or in the subject. */
    @Test
    fun chargesThatNameNoSubscription() =
        check(
            mail(
                "Upcoming payment",
                "Your next monthly payment of £10.99 for Skylight Music will be taken on 1 February.",
            ),
            mail(
                "Nächste Abbuchung",
                "Tarif: Plus\nNächste Zahlung: 5. Februar 2027\nBetrag: 9,99 €",
            ),
        )
}
