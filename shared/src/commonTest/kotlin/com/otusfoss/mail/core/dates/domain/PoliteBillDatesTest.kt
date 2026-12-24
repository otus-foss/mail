package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** Bills asked for in plain or polite words, and papers that have a last day. */
class PoliteBillDatesTest {
    @Test
    fun whatCanOrShouldBePaidByADayIsDue() =
        check(
            tuesday("versare", "Potete versare l'importo di CHF 80 entro il 29 gennaio.", DUE),
            tuesday("mandi", "Ci inviate la ricevuta firmata entro il 29 gennaio, per favore.", DUE),
            tuesday("überweise", "Bitte überweise mir die 45 Franken bis am 29. Januar.", DUE),
            tuesday("bonifico", "Può pagare con bonifico entro il 29 gennaio.", DUE),
            tuesday("verser", "La cotisation de CHF 60 est à verser avant le 29 janvier.", DUE),
            tuesday("renvoyer", "Les attestations sont à renvoyer au plus tard le 29 janvier.", DUE),
            tuesday("Restbetrag", "Restbetrag: CHF 300 bis 29. Januar.", DUE),
            tuesday("Saldo", "Saldo: € 200 entro il 29 gennaio.", DUE),
        )

    @Test
    fun waysToPayDiscountsAndOffersAreNotDue() =
        check(
            tuesday("sconto", "Puoi pagare entro il 29 gennaio con il 10% di sconto."),
            tuesday("offre", "Vous pouvez profiter de l'offre jusqu'au 29 janvier."),
            tuesday("Karte", "Sie können bis am 29. Januar bequem mit Karte bezahlen."),
            tuesday("bare", "Puoi pagare entro il 29 gennaio."),
            tuesday("can pay", "You can pay the amount due by 29 January."),
        )
}
