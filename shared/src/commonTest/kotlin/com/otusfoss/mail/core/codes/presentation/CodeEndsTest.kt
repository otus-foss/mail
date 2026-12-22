package com.otusfoss.mail.core.codes.presentation

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.notifications.data.expiresAt
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** What the screens are told about a code, from the text at hand, the record of the mail, and the switch. */
class CodeEndsTest {
    private var on = true
    private var recorded: Duration? = null
    private val ends = CodeEnds({ on }) { recorded }
    private val message = mail("2026-12-22T14:22:00Z")
    private val plain = SignInCode("482913")
    private val timed = SignInCode("482913", 10.minutes)

    @Test
    fun theLifetimeOfTheTextAtHandComesFirst() {
        recorded = 30.minutes

        assertEquals(at("2026-12-22T14:32:00Z"), ends.of(message, timed)?.lastMinute)
    }

    @Test
    fun aListThatKnowsNoLifetimeTakesTheOneTheRecordHolds() {
        assertNull(ends.of(message, plain))
        assertEquals(at("2026-12-23T14:22:00Z"), ends.offeredUntil(message, plain))

        recorded = 30.minutes

        assertEquals(at("2026-12-22T14:52:00Z"), ends.of(message, plain)?.lastMinute)
        assertEquals(at("2026-12-22T14:53:00Z"), ends.offeredUntil(message, plain))
    }

    @Test
    fun whileTheSwitchIsOffNoCodeEnds() {
        recorded = 30.minutes
        on = false

        assertNull(ends.of(message, timed))
        assertNull(ends.offeredUntil(message, plain))
        assertNull(CodeEnds().of(message, timed))
        assertNull(CodeEnds().offeredUntil(message, timed))

        on = true

        assertEquals(at("2026-12-22T14:33:00Z"), ends.offeredUntil(message, timed))
    }

    @Test
    fun aMessageWithoutAnArrivalHasNoEnd() {
        val supplied = mailMessage("m2", received = ReceivedAt("2026-12-22", "14:22"))

        assertNull(ends.of(supplied, timed))
        assertNull(ends.offeredUntil(supplied, timed))
    }

    @Test
    fun theEndCountsFromTheArrivalWhateverClockTimeTheListWroteDown() {
        // A list loaded in Tokyo writes the same arrival nine hours later.
        val loadedInTokyo = message.copy(received = ReceivedAt("2026-12-22", "23:22"))

        assertEquals(ends.of(message, timed), ends.of(loadedInTokyo, timed))
        assertEquals(at("2026-12-22T14:33:00Z"), ends.offeredUntil(loadedInTokyo, timed))
    }

    @Test
    fun aMailInTheFirstHalfPastTwoOfTheAutumnNightEndsAsItsAlertSays() {
        // Zurich's clocks go back from 3:00 to 2:00 on 31 October 2027, so 2:30 happens twice.
        val first = mail("2027-10-31T00:30:00Z", ReceivedAt("2027-10-31", "02:30"))
        val end = ends.of(first, timed)

        assertEquals(at("2027-10-31T00:41:00Z"), end?.expiresAt)
        assertEquals(timed.expiresAt(at("2027-10-31T00:30:00Z")), end?.expiresAt)
    }

    private fun mail(
        arrived: String,
        received: ReceivedAt = ReceivedAt("2026-12-22", "14:22"),
    ) = mailMessage("m1", received = received).copy(arrived = at(arrived))

    private fun at(instant: String) = Instant.parse(instant)
}
