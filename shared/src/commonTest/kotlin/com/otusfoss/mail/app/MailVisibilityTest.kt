package com.otusfoss.mail.app

import com.otusfoss.mail.core.messages.presentation.MailClock
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class MailVisibilityTest {
    private val changes = ServerChanges()
    private val visibility = MailVisibility()
    private var reloads = 0

    @Test
    fun pushesReloadOnlyWhileMailIsShownAndOnceWhenItComesBack() =
        runTest {
            backgroundScope.launch { reloadWhileShown(changes.changes, visibility.shown) { reloads++ } }
            runCurrent()
            push()
            assertEquals(1, reloads)

            visibility.hide()
            runCurrent()
            push()
            push()
            assertEquals(1, reloads, "Nothing loads while Mail is off screen")
            visibility.show()
            runCurrent()
            assertEquals(2, reloads, "One reload catches up on what came meanwhile")
        }

    @Test
    fun showingAgainWithoutPushesReloadsNothing() =
        runTest {
            backgroundScope.launch { reloadWhileShown(changes.changes, visibility.shown) { reloads++ } }
            runCurrent()
            visibility.hide()
            runCurrent()
            visibility.show()
            runCurrent()
            assertEquals(0, reloads)
        }

    @Test
    fun checksRunOnShowingAndEveryIntervalOnlyWhileShown() =
        runTest {
            var checks = 0
            backgroundScope.launch { checkWhileShown(visibility.shown, { 30.seconds }) { checks++ } }
            runCurrent()
            assertEquals(1, checks, "Mail on screen checks at once")
            advanceTimeBy(31.seconds)
            assertEquals(2, checks)

            visibility.hide()
            advanceTimeBy(120.seconds)
            assertEquals(2, checks, "Nothing checks while Mail is off screen")
            visibility.show()
            runCurrent()
            assertEquals(3, checks, "Coming back checks at once")
        }

    @Test
    fun mailStaysShownWhenANewScreenComesBeforeTheOldOneGoes() {
        visibility.show()
        visibility.show()
        visibility.hide()
        assertTrue(visibility.shown.value, "The new screen is up")
        visibility.hide()
        assertFalse(visibility.shown.value)
        visibility.show()
        assertTrue(visibility.shown.value)
    }

    @Test
    fun aNewDayReloadsAsMailComesOnScreenAndNotWhileItStays() =
        runTest {
            var now = Instant.parse("2027-03-10T22:00:00Z")
            var zone: TimeZone = TimeZone.UTC
            val clock = MailClock({ now }, { zone })
            backgroundScope.launch { clock.reloadOnNewDay(visibility.shown) { reloads++ } }
            runCurrent()
            comeBack()
            assertEquals(0, reloads, "The same day")

            now = Instant.parse("2027-03-11T07:00:00Z")
            clock.read()
            runCurrent()
            assertEquals(0, reloads, "Rows stay while Mail stays on screen over midnight")
            comeBack()
            assertEquals(1, reloads)

            zone = TimeZone.of("Europe/Zurich")
            comeBack()
            assertEquals(2, reloads, "Another zone moves the times on the rows")
            zone = TimeZone.of("America/Los_Angeles")
            comeBack()
            assertEquals(3, reloads, "There it is still the day before")
        }

    private fun TestScope.comeBack() {
        visibility.hide()
        runCurrent()
        visibility.show()
        runCurrent()
    }

    private fun TestScope.push() {
        changes.changed()
        runCurrent()
    }
}
