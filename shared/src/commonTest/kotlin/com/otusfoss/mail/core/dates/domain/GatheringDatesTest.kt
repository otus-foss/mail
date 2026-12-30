package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val EVENING = "Event 2027-01-23 19:00"

/** Get-togethers between people: said to the reader, with a day and an hour, and agreed. */
class GatheringDatesTest {
    @Test
    fun whatIsAgreedOrHostedOrExpectsTheReaderIsADate() =
        check(
            tuesday("abgemacht", "Es bleibt dabei: wir grillieren am Samstag, 23. Januar um 19 Uhr bei uns.", EVENING),
            tuesday("attend", "Salut Noé, on vous attend samedi 23 janvier à 19h chez nous.", EVENING),
            tuesday("aspettiamo", "Ciao Gia, vi aspettiamo sabato 23 gennaio alle 19:00 da noi.", EVENING),
            tuesday("still on", "Hi Priya, we're still on for Saturday 23 January at 7pm.", EVENING),
            tuesday("ours", "Dinner is at ours on Saturday 23 January at 7pm, the whole crew.", EVENING),
            tuesday("lade", "Ich lade euch am Samstag, 23. Januar um 19 Uhr zum Essen ein.", EVENING),
            tuesday("convenu", "Comme convenu, repas chez moi samedi 23 janvier à 19h.", EVENING),
        )

    @Test
    fun whatWasAgreedAtHomeNeedsNoHour() =
        check(
            tuesday(
                "feiern",
                "es bleibt dabei, wir feiern am Sonntag, 24. Januar bei uns. Bring nichts mit ausser Hunger!",
                "Event 2027-01-24",
            ),
            tuesday("no hour", "On vous attend samedi 23 janvier chez nous."),
            tuesday("no agreement", "Wir feiern am Sonntag, 24. Januar bei uns."),
        )

    @Test
    fun aRemarkOnWhatNotToBringTakesNothingBack() =
        check(
            tuesday("portate", "Vi aspettiamo sabato 23 gennaio alle 19:00 da noi, non portate nulla!", EVENING),
            tuesday("Geschenke", "Abgemacht: Samstag, 23. Januar um 19 Uhr bei uns, keine Blumen mitbringen.", EVENING),
            tuesday("nichts", "Wir erwarten euch am Samstag, 23. Januar um 19 Uhr bei uns, bring nichts mit.", EVENING),
            tuesday("off", "Sabato 23 gennaio alle 19:00 non si mangia da noi."),
        )

    @Test
    fun proposalsFirmsAndOtherPeoplesEveningsAreNone() =
        check(
            tuesday("time?", "Hast du am Samstag, 23. Januar um 19 Uhr Zeit? Wir könnten grillieren."),
            tuesday("idea", "On pourrait se voir samedi 23 janvier à 19h, qu'en penses-tu ?"),
            tuesday("maybe", "Forse sabato 23 gennaio alle 19:00 da me, ti faccio sapere."),
            tuesday("casual", "Saturday 23 January at seven, at mine?"),
            tuesday("open", "Join us on Saturday 23 January at 7pm, everyone is welcome."),
            tuesday("25 Jahre", "Wir feiern 25 Jahre mit allen Kunden am Samstag, 23. Januar um 19 Uhr."),
            tuesday("theirs", "Marco and Lena are having dinner at theirs on Saturday 23 January at 7pm."),
            tuesday("reply by", "Nous vous invitons à répondre avant samedi 23 janvier à 19h.", "Due 2027-01-23"),
            tuesday("prices", "Es gilt unsere neue Preisliste ab Samstag, 23. Januar um 19 Uhr."),
        )
}
