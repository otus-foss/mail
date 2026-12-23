package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.mail.core.mailbox.MailboxRole
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** The code on the open mail's card, through each state it can be in. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CodeItemTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val scene by lazy { CodeScene(compose) }

    private fun assertShows(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertIsDisplayed() }

    private fun assertHides(vararg texts: String) = texts.forEach { compose.onNodeWithText(it).assertDoesNotExist() }

    private fun tap(label: String) = compose.onNodeWithText(label).performClick()

    private fun bounds(text: String) =
        compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun aMailThatNamesNoTimeSaysOnlyWhatTheCodeIs() {
        scene.lifetime = null
        scene.open()

        assertShows(SHOWN_CODE, "One-time code", "Copy")
        scene.tick("2027-06-01T00:00:00Z")
        assertShows(SHOWN_CODE, "One-time code", "Copy")
    }

    @Test
    fun aCodeExpiresOnScreenWithoutMovingAnything() {
        scene.open()
        assertShows(SHOWN_CODE, "Valid until 14:32", "Copy")
        val code = bounds(SHOWN_CODE)
        val button = bounds("Copy")

        scene.tick("2026-12-22T14:32:59Z")
        assertShows("Valid until 14:32", "Copy")
        scene.tick("2026-12-22T14:33:00Z")

        assertShows(SHOWN_CODE, "Expired at 14:32", "Delete")
        assertHides("Copy", "Valid until 14:32")
        assertEquals(code, bounds(SHOWN_CODE))
        assertEquals(button.right, bounds("Delete").right, 1f)
        assertEquals(button.center.y, bounds("Delete").center.y, 1f)
    }

    @Test
    fun copyingCopiesTheDigitsAloneAndAnEndReplacesCopied() {
        scene.open()

        tap("Copy")
        compose.waitForIdle()

        assertShows("Copied", SHOWN_CODE, "Delete")
        assertEquals("482913", scene.copied())
        scene.tick("2026-12-22T14:33:00Z")
        assertShows(SHOWN_CODE, "Expired at 14:32", "Delete")
        assertHides("Copied", "Copy")
    }

    @Test
    fun aCodeThatEndedBeforeTheMailWasOpenedIsOnlyAWord() {
        scene.open(at = "2026-12-22T14:33:00Z")

        assertShows("Code expired")
        assertHides(SHOWN_CODE, "Copy", "Delete")
        compose.onNodeWithText("Code expired").assertHasNoClickAction()
    }

    @Test
    fun aPressThatBeganOnCopyDoesNotDeleteTheMailWhenTheCodeEndsUnderIt() {
        scene.open(at = "2026-12-22T14:32:00Z")

        compose.onNodeWithText("Copy").performTouchInput { down(center) }
        scene.tick("2026-12-22T14:33:00Z")
        compose.mainClock.advanceTimeBy(1_000)
        compose.onNodeWithText("Delete").performTouchInput { up() }
        compose.waitForIdle()

        assertEquals(emptyList<MailboxRole?>(), scene.movedTo)
        assertNull(scene.copied())
    }

    @Test
    fun aDoubleTapOnCopyCopiesAndKeepsTheMail() {
        scene.open()

        tap("Copy")
        compose.mainClock.advanceTimeBy(100)
        tap("Delete")
        compose.waitForIdle()

        assertEquals("482913", scene.copied())
        assertEquals(emptyList<MailboxRole?>(), scene.movedTo)
    }

    @Test
    fun anExpiredCodeOffersDeleteThatDeletesTheMail() {
        scene.open()
        scene.tick("2026-12-22T15:00:00Z")
        compose.passDoubleTap()

        tap("Delete")
        compose.waitForIdle()

        assertEquals(listOf(MailboxRole.Trash), scene.movedTo)
    }

    @Test
    fun mailThatCannotBeDeletedHasNoButtonOnAnExpiredCode() {
        scene.deletable = false
        scene.open()
        val code = bounds(SHOWN_CODE)

        scene.tick("2026-12-22T14:33:00Z")

        assertShows(SHOWN_CODE, "Expired at 14:32")
        assertHides("Copy", "Delete")
        assertEquals(code, bounds(SHOWN_CODE))
    }

    @Test
    fun aCodeThatEndsOnAnotherDayNamesTheDayInTheDateOrderOfSettings() {
        scene.lifetime = 2.days
        scene.open()
        assertShows("Valid until Thu 24 Dec, 14:22")

        scene.tick("2026-12-24T14:23:00Z")

        assertShows("Expired at 14:22")
        scene.tick("2026-12-25T00:00:00Z")
        assertShows("Expired Thu 24 Dec, 14:22")
    }

    @Test
    fun aMonthFirstFormatPutsTheMonthFirstAndAnotherYearIsNamed() {
        scene.format = DateFormatPreference.MonthDayYearSlashes
        scene.arrived = Instant.parse("2025-01-25T14:22:00Z")
        scene.open(at = "2025-01-25T14:25:00Z")

        scene.tick("2026-12-22T14:25:00Z")

        assertShows("Expired Sat Jan 25, 2025, 14:32")
    }

    @Test
    fun aDayFirstFormatNamesAnotherYearAfterTheMonth() {
        scene.arrived = Instant.parse("2027-01-25T14:22:00Z")
        scene.open(at = "2026-12-31T12:00:00Z")

        assertShows("Valid until Mon 25 Jan 2027, 14:32")
    }

    @Test
    fun turningFindDatesOffBringsBackCopyAndTurningItOnExpiresTheCodeAgain() {
        scene.open(at = "2026-12-22T15:00:00Z")
        assertShows("Code expired")

        scene.findDates = false
        compose.waitForIdle()

        assertShows(SHOWN_CODE, "One-time code", "Copy")
        assertHides("Code expired", "Delete")
        scene.findDates = true
        compose.waitForIdle()
        assertShows("Code expired")
        assertHides("Copy")
    }

    @Test
    fun theRecordOfTheMailBringsTheLifetimeAfterTheCodeShows() {
        scene.lifetime = null
        scene.open()
        assertShows("One-time code", "Copy")

        scene.recorded = 10.minutes
        compose.waitForIdle()

        assertShows("Valid until 14:32", "Copy")
    }

    @Test
    fun theRecordThatComesLateCanEndACodeAtOnce() {
        scene.lifetime = null
        scene.open(at = "2026-12-22T15:00:00Z")

        scene.recorded = 10.minutes
        compose.waitForIdle()

        assertShows("Expired at 14:32", "Delete")
        assertHides("Copy")
    }

    @Test
    fun aMoveEastOfTheListsZoneRenamesTheEndAndKeepsItsMoment() {
        scene.loadedIn = TimeZone.of("Europe/Zurich")
        scene.zone = TimeZone.of("Europe/Zurich")
        scene.open()
        assertShows("Valid until 15:32")

        scene.zone = TimeZone.of("Asia/Tokyo")
        scene.tick("2026-12-22T14:32:59Z")
        assertShows("Valid until 23:32", "Copy")

        scene.tick("2026-12-22T14:33:00Z")
        assertShows("Expired at 23:32", "Delete")
    }

    @Test
    fun aMoveWestOfTheListsZoneKeepsACodeThatStillWorks() {
        scene.loadedIn = TimeZone.of("Europe/Zurich")
        scene.zone = TimeZone.of("America/New_York")
        scene.open()
        assertShows("Valid until 9:32", "Copy")

        scene.tick("2026-12-22T14:33:00Z")
        assertShows("Expired at 9:32", "Delete")
    }

    @Test
    fun aMailInTheFirstHalfPastTwoOfTheAutumnNightEndsTenMinutesLater() {
        // Zurich's clocks go back from 3:00 to 2:00 on 31 October 2027, so 2:30 happens twice.
        scene.loadedIn = TimeZone.of("Europe/Zurich")
        scene.zone = TimeZone.of("Europe/Zurich")
        scene.arrived = Instant.parse("2027-10-31T00:30:00Z")
        scene.open(at = "2027-10-31T00:35:00Z")
        assertShows("Valid until 2:40", "Copy")

        scene.tick("2027-10-31T00:41:00Z")
        assertShows("Expired at 2:40", "Delete")
    }

    @Test
    fun aRightToLeftLayoutKeepsTheGroupsInOrder() {
        scene.direction = LayoutDirection.Rtl
        scene.open()

        val layouts = mutableListOf<TextLayoutResult>()
        compose
            .onNodeWithText(SHOWN_CODE, useUnmergedTree = true)
            .fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult]
            .action
            ?.invoke(layouts)
        val first = layouts.single().getBoundingBox(SHOWN_CODE.indexOf('4'))
        val second = layouts.single().getBoundingBox(SHOWN_CODE.indexOf('9'))

        assertNotEquals(first, second)
        assertTrue("482 must stand left of 913: $first, $second", first.left < second.left)
    }
}
