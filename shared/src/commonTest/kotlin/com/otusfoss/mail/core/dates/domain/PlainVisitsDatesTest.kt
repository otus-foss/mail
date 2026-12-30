package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val VISIT = "Event 2027-01-22"

/** Visits said in the active voice, confirmed for a named one, or offered in answer to an enquiry. */
class PlainVisitsDatesTest {
    @Test
    fun aBookedOrPromisedVisitNeedsNoTime() =
        check(
            tuesday("booked", "We've booked a technician to check your alarm panel on Friday 22 January.", VISIT),
            tuesday("coming", "I can do your flue Friday the 22nd, I'll be with you in the morning.", VISIT),
            tuesday("komme", "Ich komme am Freitag, den 22. bei dir vorbei und stimme das Cembalo.", VISIT),
            tuesday("passerai", "Salut, je passerai chez toi le vendredi 22 pour regarder la pompe.", VISIT),
            tuesday("passero", "Ciao, passerò da te venerdì 22 ad accordare la spinetta.", VISIT),
        )

    @Test
    fun whatOnlySoundsLikeAPromiseIsNone() =
        check(
            tuesday("neighbour", "We have booked an electrician for your neighbour on Friday 22 January."),
            tuesday("not theirs", "We've booked a surveyor to look at the car park on Friday 22 January."),
            tuesday("flat above", "Wir haben einen Monteur für die Wohnung über Ihnen am Freitag, den 22. gebucht."),
            tuesday("figure", "I'll be with you in spirit when you give your talk on Friday the 22nd."),
            tuesday("phone", "Our plumber will call the office about your bill on Friday 22 January."),
            tuesday("bins", "We'll be round for your bins on Friday the 22nd."),
            tuesday("moved", "I'm afraid we will be with you a week later than Friday 22 January."),
            tuesday("maybe", "Forse passerò da te venerdì 22."),
            tuesday("weather", "La neige passera chez vous le vendredi 22."),
            tuesday("two days", "I'll be with you on Friday the 22nd. The invoice is from 3 March."),
        )

    @Test
    fun aPetNamedInTheSubjectIsBroughtByTheReader() =
        check(
            mail(
                "Nutmeg is booked in",
                "Just to confirm that Nutmeg has an appointment on Friday 29 January at 4pm.\n" +
                    "Please bring her card.",
                "Event 2027-01-29 16:00",
            ),
            mail(
                "Waffle's appointment",
                "We're looking forward to seeing Waffle on Friday 29 January at 4pm.",
                "Event 2027-01-29 16:00",
            ),
            mail("Fred's appointment", "Just to confirm that Fred has an appointment on Friday 29 January at 3pm."),
        )

    @Test
    fun anAnswerToAnEnquiryMayOfferATime() =
        check(
            tuesday(
                "german",
                "Danke für Ihre Anfrage. Sie können den Schopf gerne am 9. März um 11 Uhr besichtigen.",
                "Event 2027-03-09 11:00",
            ),
            tuesday(
                "french",
                "Merci de votre demande. Vous pouvez visiter le local le 9 mars à 11h.",
                "Event 2027-03-09 11:00",
            ),
            tuesday(
                "english",
                "Thanks for your enquiry. You're welcome to come and see the shed on 9 March at 11am.",
                "Event 2027-03-09 11:00",
            ),
            tuesday("from then on", "Thanks for your message. You can view the talk from Monday 18 January at 9am."),
        )

    @Test
    fun theNextSentenceMaySayWhenItStarts() =
        check(
            tuesday(
                "coach",
                "Just to say you've got your seat for the outing on Friday 12 March. The coach leaves at 8.45 sharp.",
                "Event 2027-03-12 08:45",
            ),
            tuesday(
                "car",
                "Ihr habt eure Plätze für die Fahrt am Freitag, 12. März. Der Car fährt um 07.30 Uhr ab.",
                "Event 2027-03-12 07:30",
            ),
        )

    @Test
    fun whatIsTriedForNothingEndsAsATrial() =
        check(
            tuesday("english", "You're trying Planwise Plus free until 29 January.", "TrialEnd 2027-01-29"),
            tuesday("german", "Du testest Rezeptheft Plus noch bis 29. Januar kostenlos.", "TrialEnd 2027-01-29"),
            tuesday("french", "Vous essayez Planwise gratuitement jusqu'au 29 janvier.", "TrialEnd 2027-01-29"),
            tuesday("italian", "Sta provando Planwise gratis fino al 29 gennaio.", "TrialEnd 2027-01-29"),
            tuesday("free entry", "Sie testen bis 29. Januar die neue Anlage, der Zutritt ist kostenlos."),
        )

    @Test
    fun aClosureAThanksAndASemicolonAskNothing() =
        check(
            tuesday("shut", "Die Ludothek bleibt bis Freitag, den 29. geschlossen, bitte bringen Sie nichts vorbei."),
            tuesday("thanks", "Merci de votre fidélité : avant vendredi 29, tout est à moitié prix."),
            tuesday("semicolon", "Let us know by all means; the band plays before Friday the 29th."),
        )
}
