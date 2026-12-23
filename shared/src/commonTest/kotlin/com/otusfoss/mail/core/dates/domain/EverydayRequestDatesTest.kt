package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test

private const val DUE = "Due 2027-02-15"

/** How people ask in passing: with "please" and a full stop, with "I need your", with a parted verb. */
class EverydayRequestDatesTest {
    @Test
    fun aPoliteRequestWithAFullStopAsks() =
        check(
            tuesday("could", "Could you settle the balance by 15 February 2027 please.", DUE),
            tuesday("would", "Would you sort the deposit by 15 February 2027 please.", DUE),
            tuesday("come", "Please let us know by 15 February 2027 if you can come.", DUE),
            tuesday("join", "Please tell us by 15 February 2027 whether you'll be joining us.", DUE),
            tuesday("german", "Meldet euch bitte bis zum 15. Februar 2027 bei Ursi an.", DUE),
        )

    @Test
    fun whatTheSenderNeedsIsAskedFor() =
        check(
            tuesday("need", "I need your menu choices by 15 February 2027.", DUE),
            tuesday("italian", "Mi serve il foglio firmato entro il 15 febbraio 2027.", DUE),
            tuesday("plural", "Mi servono i vostri nomi entro il 15 febbraio 2027.", DUE),
            tuesday("french", "Il me faut votre autorisation avant le 15 février 2027.", DUE),
        )

    @Test
    fun whatIsNobodysDutyStaysOut() =
        check(
            tuesday("lure", "Could you save even more? Shop by 15 February 2027 please."),
            tuesday("rating", "Could you rate us by 15 February 2027 please."),
            tuesday("luck", "I need your luck: the results are out by 15 February 2027."),
            tuesday("wish", "Mi serve una vacanza entro il 15 febbraio 2027."),
            tuesday("car", "Mi serve la macchina entro il 15 febbraio 2027, quindi la ritiro prima dal meccanico."),
            tuesday("Anna", "Could you please tell Anna that she has to pay by 15 February 2027."),
            tuesday(
                "landlord",
                "I need your landlord to fix the damp by 15 February 2027, otherwise I will write to the council.",
            ),
            tuesday("marvel", "Could you believe it, by 15 February 2027 we are ten years old."),
        )
}
