package com.otusfoss.mail.core.codes.presentation

import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.testing.mailMessage
import kotlinx.datetime.TimeZone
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
    private val message = mailMessage("m1", received = ReceivedAt("2026-12-22", "14:22"))
    private val plain = SignInCode("482913")
    private val timed = SignInCode("482913", 10.minutes)

    @Test
    fun theLifetimeOfTheTextAtHandComesFirst() {
        recorded = 30.minutes

        assertEquals(at("2026-12-22T14:32:00Z"), ends.of(message, timed, TimeZone.UTC)?.lastMinute)
    }

    @Test
    fun aListThatKnowsNoLifetimeTakesTheOneTheRecordHolds() {
        assertNull(ends.of(message, plain, TimeZone.UTC))
        assertEquals(at("2026-12-23T14:22:00Z"), ends.offeredUntil(message, plain, TimeZone.UTC))

        recorded = 30.minutes

        assertEquals(at("2026-12-22T14:52:00Z"), ends.of(message, plain, TimeZone.UTC)?.lastMinute)
        assertEquals(at("2026-12-22T14:53:00Z"), ends.offeredUntil(message, plain, TimeZone.UTC))
    }

    @Test
    fun whileTheSwitchIsOffNoCodeEnds() {
        recorded = 30.minutes
        on = false

        assertNull(ends.of(message, timed, TimeZone.UTC))
        assertNull(ends.offeredUntil(message, plain, TimeZone.UTC))
        assertNull(CodeEnds().of(message, timed, TimeZone.UTC))
        assertNull(CodeEnds().offeredUntil(message, timed, TimeZone.UTC))

        on = true

        assertEquals(at("2026-12-22T14:33:00Z"), ends.offeredUntil(message, timed, TimeZone.UTC))
    }

    @Test
    fun aDateThatDoesNotReadLeavesTheCodeWithoutAnEnd() {
        val unread = mailMessage("m2", received = ReceivedAt("", ""))

        assertNull(ends.of(unread, timed, TimeZone.UTC))
        assertNull(ends.offeredUntil(unread, timed, TimeZone.UTC))
    }

    private fun at(instant: String) = Instant.parse(instant)
}
