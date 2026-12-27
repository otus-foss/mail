package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DAY = "Event 2027-02-04"
private const val AT_TEN = "$DAY 10:00"

/** Visits that no noun names: an invitation, somebody coming home, a confirmation with a colon. */
class ComingVisitDatesTest {
    @Test
    fun theSenderExpectsTheReader() =
        check(
            tuesday("seeing you", "We look forward to seeing you on 4 February 2027 at 10:00.", AT_TEN),
            tuesday("wir sehen uns", "Wir sehen uns am Donnerstag, 4. Februar 2027 um 10:00 Uhr.", AT_TEN),
            tuesday("attendons", "Nous vous attendons le jeudi 4 février 2027 à 10h00.", AT_TEN),
            tuesday("aspettiamo", "La aspettiamo giovedì 4 febbraio 2027 alle 10:00.", AT_TEN),
            tuesday("no time", "We look forward to seeing you on 4 February 2027."),
            tuesday("off", "We won't see you on 4 February 2027 at 10:00."),
            tuesday("asked", "Could we see you on 4 February 2027 at 10:00?"),
        )

    @Test
    fun anInvitationToTalk() =
        check(
            tuesday("interview", "We'd like to invite you to an interview on 4 February 2027 at 10:00.", AT_TEN),
            tuesday("Gespräch", "Gerne laden wir Sie zu einem Gespräch ein: 4. Februar 2027, 10:00 Uhr.", AT_TEN),
            tuesday("a sale", "We invite you to our sale on 4 February 2027 at 10:00."),
        )

    @Test
    fun somebodyComingHome() =
        check(
            tuesday("property", "A heating engineer will call at your property on 4 February 2027.", DAY),
            tuesday("vorbei", "Unser Monteur kommt am 4. Februar 2027 bei Ihnen vorbei.", DAY),
            tuesday("domicile", "Le ramoneur passera à votre domicile le 4 février 2027.", DAY),
            tuesday("driver", "Our driver will call at your property on 4 February 2027."),
            tuesday("parcel", "Your parcel will come to your address on 4 February 2027."),
            tuesday("no coming", "New rules apply to your home from 4 February 2027."),
            tuesday("asked", "Can our engineer call at your property on 4 February 2027?"),
            tuesday("a last day", "We come to your home, and prices are fixed until 4 February 2027."),
        )

    @Test
    fun theSenderComesToTheReader() =
        check(
            tuesday("to you", "We'll come to you on Thursday 4 February at 10am.", AT_TEN),
            tuesday("round", "I'll come round on Thursday 4 February at 10am to look at the boiler.", AT_TEN),
            tuesday("zu Ihnen", "Wir kommen am Donnerstag, 4. Februar um 10 Uhr zu Ihnen.", AT_TEN),
            tuesday("um zu", "Wir kommen am Donnerstag, 4. Februar um 10 Uhr, um die Türen zu montieren.", AT_TEN),
            tuesday("chez vous", "Nous venons chez vous le jeudi 4 février à 10h pour poser les portes.", AT_TEN),
            tuesday("da lei", "Passo da lei giovedì 4 febbraio alle 10 per il contatore.", AT_TEN),
            tuesday("a montare", "Veniamo a montare le porte giovedì 4 febbraio alle 10.", AT_TEN),
        )

    @Test
    fun anAnswerATourAndAReturnAreNoVisit() =
        check(
            tuesday("an answer", "We'll come back to you on Thursday 4 February at 10."),
            tuesday("a tour", "We're coming to you: our roadshow stops in Leeds on 4 February."),
            tuesday("a bus", "Wir kommen zu euch! Am 4. Februar steht unser Bus auf dem Marktplatz."),
            tuesday("a return", "Ich komme am 4. Februar zu dir zurück."),
            tuesday("a street", "Wir kommen am 4. Februar in Ihre Straße und verlegen dort neue Kabel."),
            tuesday("a town", "Am 4. Februar kommen wir mit dem Foodtruck zu euch nach Fahrdorf! Es gibt Burger."),
            tuesday("advice", "I'm coming to you for advice: our lease ends on 4 February."),
            tuesday("photos", "Passo le foto da te scattate alla redazione, che le stampa il 4 febbraio."),
            tuesday("an offer", "If you like, we'll come to you on Thursday 4 February at 10am."),
        )

    @Test
    fun aConfirmationThatHeadsItsDate() =
        check(
            tuesday("next line", "Dein Termin ist gebucht:\n\nDonnerstag, 04.02.2027, 10:00 Uhr", AT_TEN),
            tuesday("same line", "La tua prenotazione è confermata: 4 febbraio 2027 alle 10:00.", AT_TEN),
            tuesday("cancelled", "Your booking is cancelled, not confirmed:\n4 February 2027, 10:00"),
        )

    @Test
    fun writingOrCheckingPapersBringsNobody() =
        check(
            tuesday("write", "Our team will write to you on 4 February 2027."),
            tuesday("documents", "We will check your documents on 4 February 2027."),
            tuesday("Unterlagen", "Wir prüfen Ihre Unterlagen am 4. Februar 2027."),
            tuesday("repair", "We will repair your boiler on 4 February 2027.", DAY),
        )

    @Test
    fun aRuleACallOrAnOfferBringsNobody() =
        check(
            tuesday("in effect", "The new rules come into effect at your property on 4 February 2027."),
            tuesday("calls", "Incoming calls to your home will stop on 4 February 2027."),
            tuesday("if you agree", "If you agree, our engineer will come to your home on 4 February 2027."),
            tuesday("on consent", "Your appointment is on 4 February 2027 at 09:00 if you accept."),
            tuesday("if not", "Our engineer will come to your home on 4 February 2027, ring us if you cannot.", DAY),
        )
}
