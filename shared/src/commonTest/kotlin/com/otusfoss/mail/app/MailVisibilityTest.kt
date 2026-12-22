package com.otusfoss.mail.app

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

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

    private fun TestScope.push() {
        changes.changed()
        runCurrent()
    }
}
