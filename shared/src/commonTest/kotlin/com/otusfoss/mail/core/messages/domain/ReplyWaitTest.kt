package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class ReplyWaitTest {
    private val friday = LocalDateTime(2026, 10, 30, 14, 30)
    private val picked = ReplyWait.Until(LocalDateTime(2026, 11, 5, 17, 0))

    @Test
    fun readyMadeWaitsEndAtEightThatManyDaysAfterSending() {
        assertEquals(
            listOf(
                LocalDateTime(2026, 11, 2, 8, 0),
                LocalDateTime(2026, 11, 6, 8, 0),
                LocalDateTime(2026, 11, 13, 8, 0),
            ),
            REPLY_WAITS.map { it.remindAt(friday) },
        )
    }

    @Test
    fun aReadyMadeWaitMovesWithTheSendButAPickedTimeStays() {
        val monday = LocalDateTime(2026, 11, 2, 8, 0)
        assertEquals(LocalDateTime(2026, 11, 9, 8, 0), ReplyWait.Days(7).remindAt(monday))
        assertEquals(picked.at, picked.remindAt(monday))
    }

    @Test
    fun aPickedTimeTheMailGoesOutAfterBecomesThreeDays() {
        assertEquals(ReplyWait.Days(3), picked.after(picked.at), "The mail cannot come back as it goes out")
        assertEquals(LocalDateTime(2026, 11, 12, 8, 0), picked.remindAt(LocalDateTime(2026, 11, 9, 8, 0)))
    }
}
