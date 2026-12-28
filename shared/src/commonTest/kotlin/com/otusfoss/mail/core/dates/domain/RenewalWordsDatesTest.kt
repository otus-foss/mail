package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val RENEWS = "Renewal 2027-01-29"
private const val TRIAL = "TrialEnd 2027-01-29"

/** What a renewal or a trial's end needs. */
class RenewalWordsDatesTest {
    @Test
    fun aPhraseThatSaysRenewNeedsNothingElse() =
        check(
            DateCase("automatically after", "Example.org renews automatically on 29 January.", RENEWS),
            DateCase("automatically", "It will renew automatically on 29 January.", RENEWS),
            DateCase("set to", "Your domain is set to renew on 29 January.", RENEWS),
            DateCase("German", "Ihre Domain verlängert sich am 29.01.2027.", RENEWS),
            DateCase("French", "Date de renouvellement : 29/01/2027", RENEWS),
            DateCase("Italian", "Il dominio si rinnova automaticamente il 29/01/2027.", RENEWS),
        )

    @Test
    fun aChargeNeedsASubscription() =
        check(
            DateCase("next bill", "Your membership. Next bill date: 29 January 2027", RENEWS),
            DateCase("Abrechnung", "Dein Abo. Nächstes Abrechnungsdatum: 29.01.2027", RENEWS),
            DateCase("a plan close by", "Your plan will be charged on 29 January.", RENEWS),
            DateCase("a plan far off", "Your plan is ready. Your card will be charged on 29 January."),
            DateCase("in the subject", "Your card will be charged on 29 January.", RENEWS, "Your Plus plan"),
            DateCase("rate plan", "Rate plan: Flexible. Your card will be charged on 29 January."),
            DateCase("any plans", "Any plans? Your card will be charged on 29 January."),
            DateCase("none", "Your card will be charged on 29 January."),
        )

    @Test
    fun aTrialWithALengthOrAName() =
        check(
            DateCase("French", "Votre essai gratuit de 30 jours prendra fin le 29 janvier 2027.", TRIAL),
            DateCase("Italian", "La prova gratuita di 30 giorni scadrà il 29 gennaio 2027.", TRIAL),
            DateCase("a product", "Your trial of Boardly Pro will expire on 29 January.", TRIAL),
            DateCase("days", "Your 30-day free trial ends on 29 January.", TRIAL),
            DateCase("Tage", "Deine Testphase von 30 Tagen endet am 29.01.2027.", TRIAL),
        )

    @Test
    fun aCountOfDaysIsNoDayInSeptember() =
        check(
            tuesday("set", "Renewal date: set 30 days after activation.", subject = "Your plan"),
            tuesday("a day", "Your membership renews on 30 Sep 2027.", "Renewal 2027-09-30"),
        )
}
