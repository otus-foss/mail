package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-01-29"

/** Requests put the way people write them, and days named by their weekday alone. */
class PlainAsksDatesTest {
    @Test
    fun aWeekdayAndTheDayOfTheMonthNameADate() =
        check(
            tuesday("english", "Please drop the spare key round by Friday the 29th.", DUE),
            tuesday("german", "Bitte bringen Sie den Ordner bis Freitag, den 29. vorbei.", DUE),
            tuesday("french", "Merci de rapporter le classeur avant vendredi 29.", DUE),
            tuesday("italian", "Si prega di riportare il raccoglitore entro venerdi 29.", DUE),
            tuesday("wrong weekday", "Please drop the spare key round by Friday the 28th."),
            tuesday("no weekday", "Please drop the spare key round by the 29th."),
            tuesday("a count", "Merci de prévoir avant lundi 29 couverts."),
            tuesday("an hour", "Merci de passer avant lundi 9h."),
        )

    @Test
    fun aWeekdayProvesAYearBeyondHalfAYear() =
        check(
            tuesday("fits", "Your appointment is confirmed for Tuesday 7 September at 6pm.", "Event 2027-09-07 18:00"),
            tuesday("does not fit", "Your appointment is confirmed for Friday 7 September at 6pm."),
            tuesday("no weekday", "Your appointment is confirmed for 7 September at 6pm."),
        )

    @Test
    fun askingWhetherOrEvenIfIsNoCondition() =
        check(
            tuesday("tell me if", "Tell me by 29 January whether you can make it, and if so for how long.", DUE),
            tuesday("even if", "You must renew the parking form by 29 January 2027, even if nothing changed.", DUE),
            tuesday("auch wenn", "Bitte bestätigen Sie die Liste bis 29. Januar, auch wenn alles stimmt.", DUE),
            tuesday("me dire si", "Peux-tu me dire avant le 29 janvier si tu viens ?", DUE),
            tuesday("confermami se", "Confermami entro il 29 gennaio se ci sei.", DUE),
            tuesday("sagt mir ob", "Sagt mir bis zum 29. Januar, ob ihr mitkommt.", DUE),
            tuesday("a condition", "Please bring the old badge by 29 January 2027 if you still have it."),
            tuesday("so we can", "Please send the choices by 29 January so the kitchen can order in.", DUE),
        )

    @Test
    fun aQuestionnaireThatSomethingWaitsForIsAForm() =
        check(
            tuesday(
                "without it",
                "Bitte füllen Sie den Fragebogen bis am 29. Januar 2027 aus. Ohne ihn können wir nicht zahlen.",
                DUE,
            ),
            tuesday("a survey", "Bitte füllen Sie den Fragebogen bis am 29. Januar 2027 aus."),
        )

    @Test
    fun aQuotaThatOpensItsParagraphIsWhatTheSubjectNames() =
        check(
            mail("Quota di iscrizione", "Va versata entro il 29 gennaio sul conto del circolo.", DUE),
            mail("Notizie dal circolo", "Va versata entro il 29 gennaio sul conto del circolo."),
        )

    @Test
    fun aWrappedQuestionThatEndsInAColonStaysOneSentence() =
        check(
            tuesday(
                "wrapped",
                "We are nearly there with the papers for the year, so could you send the\n" +
                    "following by Friday 29 January:",
                DUE,
            ),
        )
}
