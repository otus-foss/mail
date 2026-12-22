package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.SpokenFor
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class SpeaksForTest {
    private var on = true
    private val dates = MailDates { on }
    private val mail = MessageKey("ada", "ticket")
    private val nothing = SpokenFor()
    private val bookingOfTheTwelfth =
        SpokenFor(booked = mapOf(DateKind.Event to setOf(setOf(LocalDate(2027, 3, 12)))))

    private fun booked() = dates.add("ada", mapOf("ticket" to record(1, leg(12))))

    @Test
    fun aBookingSpeaksForOlderDatesWithoutOne() {
        booked()

        assertEquals(bookingOfTheTwelfth, dates.speaksFor(mail))
    }

    @Test
    fun removedDatesSpeakForTheirKindsUntilUndone() {
        booked()

        val undo = dates.remove(mail)
        assertEquals(SpokenFor(removed = setOf(DateKind.Event)), dates.speaksFor(mail))

        undo()
        assertEquals(bookingOfTheTwelfth, dates.speaksFor(mail))
    }

    @Test
    fun aMailNobodyReadOrTheSwitchOffSpeaksForNothing() {
        assertEquals(nothing, dates.speaksFor(mail))
        booked()
        dates.remove(mail)

        on = false

        assertEquals(nothing, dates.speaksFor(mail))
    }
}
