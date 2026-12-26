package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.domain.CalendarDate
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.FakeDateCalendar
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Reading ahead stays out of the way while the calendar is asked. */
@OptIn(ExperimentalCoroutinesApi::class)
class ForegroundDateCalendarTest {
    private val date = MailDate(DateKind.Event, LocalDate(2027, 3, 12), source = DateSource.Booking)

    @Test
    fun aRequestCountsAsSomethingTheUserWaitsForUntilItEnds() =
        runTest {
            val foreground = Foreground()
            val calendar = FakeDateCalendar()
            val answer = CompletableDeferred<Unit>()
            calendar.held = answer
            val watched = calendar.watched(foreground)

            launch { watched.find(CalendarDate(MessageKey("ada", "m1"), date)) }
            runCurrent()
            assertEquals(1, foreground.activity.value.running)

            answer.complete(Unit)
            runCurrent()
            assertEquals(0, foreground.activity.value.running)
        }
}
