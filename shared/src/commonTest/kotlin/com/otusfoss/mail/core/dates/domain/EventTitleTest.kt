package com.otusfoss.mail.core.dates.domain

import kotlin.test.Test
import kotlin.test.assertEquals

class EventTitleTest {
    @Test
    fun theBookingsTitleGoesBeforeTheSubject() {
        assertEquals("Nachtfalter, live", eventTitle("Nachtfalter, live", "Your tickets"))
        assertEquals("Your tickets", eventTitle(null, "Re: Fwd: Your tickets"))
        assertEquals("Rechnung 1042", eventTitle("  ", "AW: Rechnung 1042"))
    }

    @Test
    fun aSendersTitleIsOneLineOfAtMostTwoHundredCharacters() {
        assertEquals("Zurich to Lisbon", eventTitle("Zurich\n\tto   Lisbon ", ""))
        assertEquals(EVENT_TITLE_LIMIT, eventTitle(null, "a".repeat(5_000)).length)
        // A character of two halves at the limit goes whole.
        val moth = "\uD83E\uDD8B"
        assertEquals("a".repeat(199), titleWithinLimit("a".repeat(199) + moth))
        assertEquals("a".repeat(198) + moth, titleWithinLimit("a".repeat(198) + moth))
    }
}
