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
    fun aConfirmationThatHeadsItsDate() =
        check(
            tuesday("next line", "Dein Termin ist gebucht:\n\nDonnerstag, 04.02.2027, 10:00 Uhr", AT_TEN),
            tuesday("same line", "La tua prenotazione è confermata: 4 febbraio 2027 alle 10:00.", AT_TEN),
            tuesday("cancelled", "Your booking is cancelled, not confirmed:\n4 February 2027, 10:00"),
        )
}
