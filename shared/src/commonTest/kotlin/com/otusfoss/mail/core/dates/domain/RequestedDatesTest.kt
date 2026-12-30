package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** A request beside a limit is a deadline with any verb, and so is a label that ends in the limit. */
class RequestedDatesTest {
    @Test
    fun anyVerbThatIsAskedForCounts() =
        check(
            tuesday("countersign", "Please countersign the lease addendum by 29 January 2027.", DUE),
            tuesday("measure", "You need to measure your window recesses before 29 January 2027.", DUE),
            tuesday("label", "Kindly label the boxes no later than 29 January 2027.", DUE),
            tuesday("drop", "Be sure to drop the fob at reception before 29 January 2027.", DUE),
            tuesday("ablesen", "Bitte lesen Sie den Wasserzähler bis am 29. Januar 2027 ab.", DUE),
            tuesday("hinterlegen", "Hinterlegen Sie den Ersatzschlüssel bitte bis zum 29. Januar 2027.", DUE),
            tuesday("vorbeibringen", "Sie müssen das Gerät bis spätestens 29. Januar 2027 vorbeibringen.", DUE),
            tuesday("déposer", "Veuillez déposer le double des clés avant le 29 janvier 2027.", DUE),
            tuesday("relever", "Merci de relever votre compteur au plus tard le 29 janvier 2027.", DUE),
            tuesday("remercions", "Nous vous remercions de régulariser ce point avant le 29 janvier 2027.", DUE),
            tuesday("leggere", "La preghiamo di leggere il contatore entro il 29 gennaio 2027.", DUE),
            tuesday("portare", "Si prega di portare il vecchio badge entro il 29 gennaio 2027.", DUE),
            tuesday("chiederei", "Le chiederei di vidimare il registro entro il 29 gennaio 2027.", DUE),
            tuesday("dimmi", "Dimmi entro il 29 gennaio 2027 che taglia porti.", DUE),
            tuesday("if you could", "If you could nip the spare key round by 29 January, that would be grand.", DUE),
        )

    @Test
    fun aQuestionAsksWithAnyVerb() =
        check(
            tuesday("could you", "Could you jot down your shoe size by 29 January 2027?", DUE),
            tuesday("könnt ihr", "Könnt ihr eure Schuhgrösse bis 29. Januar 2027 notieren?", DUE),
            tuesday("peux-tu", "Peux-tu me griffonner ta pointure avant le 29 janvier 2027 ?", DUE),
            tuesday("me li", "Me li porti entro il 29 gennaio 2027?", DUE),
            tuesday("list to come", "Could you dig out the following by 29 January 2027:", DUE),
        )

    @Test
    fun whatALureAsksForIsNoDeadline() =
        check(
            tuesday("order", "Please order by 29 January 2027 to get it in time."),
            tuesday("reward", "Please register before 29 January 2027 and we will waive the joining fee."),
            tuesday("sender", "Please note we will repaint the stairs by 29 January 2027."),
            tuesday("bestellen", "Bitte bestellen Sie bis 29. Januar 2027."),
            tuesday("profiter", "Veuillez profiter de l'offre avant le 29 janvier 2027."),
            tuesday("approfitta", "Si prega di approfittare entro il 29 gennaio 2027."),
            tuesday("would like", "Would you like to win a hamper by 29 January 2027?"),
        )

    @Test
    fun aShortLabelThatEndsInALimitIsADeadline() =
        check(
            tuesday("needed", "Sketches needed by: 29 January 2027", DUE),
            tuesday("Antwort", "Rückmeldung Grösse bis: 29. Januar 2027", DUE),
            tuesday("rendre", "À rendre avant le 29 janvier 2027", DUE),
            tuesday("consegna", "Consegna elaborati entro: 29 gennaio 2027", DUE),
            tuesday("offer", "Sale ends by: 29 January 2027"),
            tuesday("opening", "Geöffnet bis: 29. Januar 2027"),
            tuesday("validity", "Voucher valid until, redeem by: 29 January 2027"),
            tuesday("statement", "Our plumbers finish by 29 January 2027"),
        )

    @Test
    fun aDeadlineToldToEveryoneNamesNobody() =
        check(
            tuesday("tax", "The filing deadline for federal returns is April 15, 2027."),
            tuesday("yours", "The filing deadline for your return is April 15, 2027.", "Due 2027-04-15"),
        )
}
