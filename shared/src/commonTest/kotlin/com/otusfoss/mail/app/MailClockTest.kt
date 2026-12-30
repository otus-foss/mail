package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.presentation.MailClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MailClockTest {
    private val visibility = MailVisibility()
    private var zone: TimeZone = TimeZone.UTC

    /** How far the device's clock ran ahead of the scheduler, as when a phone sleeps or its time is set. */
    private var jumped = Duration.ZERO

    @Test
    fun movesAtEachFullMinuteWithoutDrifting() =
        runTest {
            val clock = follow("2026-10-31T14:32:20.500Z")

            pass(39.seconds)
            assertEquals(at("2026-10-31T14:32:20.500Z"), clock.now)
            pass(500.milliseconds)
            assertEquals(at("2026-10-31T14:33:00Z"), clock.now)
            pass(1.minutes)
            assertEquals(at("2026-10-31T14:34:00Z"), clock.now)
        }

    @Test
    fun theDayAndAPassedMomentChangeAtMidnight() =
        runTest {
            val clock = follow("2026-10-31T23:59:30Z")
            val midnight = at("2026-11-01T00:00:00Z")
            assertEquals(LocalDate(2026, 10, 31), clock.today)
            assertFalse(clock.hasPassed(midnight))

            pass(30.seconds)

            assertEquals(LocalDate(2026, 11, 1), clock.today)
            assertTrue(clock.hasPassed(midnight))
        }

    @Test
    fun aChangedZoneShowsAtTheNextMinute() =
        runTest {
            val clock = follow("2026-10-31T14:00:00Z")

            zone = TimeZone.of("Pacific/Kiritimati")
            assertEquals(LocalDate(2026, 10, 31), clock.today)
            assertEquals(TimeZone.UTC, clock.deviceZone)
            pass(1.minutes)

            assertEquals(LocalDate(2026, 11, 1), clock.today)
            assertEquals(TimeZone.of("Pacific/Kiritimati"), clock.deviceZone)
        }

    @Test
    fun aHiddenAppLeavesTheTimeUntilItComesBack() =
        runTest {
            val clock = follow("2026-10-31T14:00:00Z")

            visibility.hide()
            pass(5.minutes)
            assertEquals(at("2026-10-31T14:00:00Z"), clock.now)
            visibility.show()
            runCurrent()

            assertEquals(at("2026-10-31T14:05:00Z"), clock.now)
        }

    @Test
    fun comingBackAfterHoursReadsTheNewDayAtOnce() =
        runTest {
            val clock = follow("2026-10-31T22:00:00Z")

            visibility.hide()
            runCurrent()
            jumped = 9.hours
            visibility.show()
            runCurrent()

            assertEquals(LocalDate(2026, 11, 1), clock.today)
        }

    @Test
    fun aClockSetWhileShownShowsWithinAMinute() =
        runTest {
            val clock = follow("2026-10-31T14:00:00Z")

            jumped = 48.hours
            pass(1.minutes)

            assertEquals(LocalDate(2026, 11, 2), clock.today)
        }

    private fun TestScope.follow(from: String): MailClock {
        val start = at(from)
        val clock = MailClock({ start + testScheduler.currentTime.milliseconds + jumped }, { zone })
        backgroundScope.launch { clock.followWhileShown(visibility.shown) }
        runCurrent()
        return clock
    }

    private fun TestScope.pass(time: Duration) {
        advanceTimeBy(time)
        runCurrent()
    }

    private fun at(instant: String) = Instant.parse(instant)
}
