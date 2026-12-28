package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.Density
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.UnsubscribedStore
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Subscriptions page in each state, and where a row leads, over [FakeNewsletters]. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class SubscriptionsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer().apply { newsletters.mail = NEWSLETTERS }
    private val kept = DeviceStore(InMemoryStringMapStore(), UnsubscribedStore)

    @Test
    fun oneRowPerNewsletterWithOneLeftBefore() {
        leftBefore()
        open()
        compose.screenshot("subscriptions/list")
    }

    @Test
    fun theListInLight() = themed(ThemeBase.Light, "subscriptions/list_light")

    @Test
    fun theListInBlack() = themed(ThemeBase.Black, "subscriptions/list_black")

    @Test
    fun rowsOfTwoAccountsSayWhichTheyBelongTo() {
        leftBefore()
        open(withBob = true)
        // Bob gets the same newsletters, and only Ada left the chess club's list.
        compose.onNode(hasText(GAZETTE) and hasContentDescription("Ada account", substring = true)).assertExists()
        compose.onNode(hasText(GAZETTE) and hasContentDescription("Bob account", substring = true)).assertExists()
        compose.screenshot("subscriptions/accounts")
    }

    @Test
    fun rowsOfOneAccountNameNone() {
        open()
        compose.onNode(hasContentDescription("Ada account", substring = true)).assertDoesNotExist()
    }

    @Test
    fun twoAccountsInLight() = themed(ThemeBase.Light, "subscriptions/accounts_light", withBob = true)

    @Test
    fun twoAccountsInBlack() = themed(ThemeBase.Black, "subscriptions/accounts_black", withBob = true)

    @Test
    fun leavingSaysSoAtOnceAndCanBeUndone() {
        open()
        // Idling would run the toast's countdown to its end, which sends the request.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription(LEAVE_GAZETTE).performClick()
        compose.waitUntil(WAIT_MILLIS) {
            compose.mainClock.advanceTimeByFrame()
            compose.onAllNodes(hasText("Undo")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.mainClock.advanceTimeBy(SETTLE_MILLIS)
        compose.screenshot("subscriptions/unsubscribing")
        compose.onNodeWithText("Undo").performClick()
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        compose.onNodeWithContentDescription(LEAVE_GAZETTE).assertExists()
        assertTrue(server.calls.none { "EmailSubmission" in it })
    }

    @Test
    fun largeTextPutsTheButtonUnderTheName() {
        leftBefore()
        open(fontScale = 2f)
        compose.screenshot("subscriptions/list_large_text")
    }

    @Test
    fun noNewsletters() {
        server.newsletters.mail = emptyList()
        open(waitFor = "No subscriptions")
        compose.screenshot("subscriptions/empty")
    }

    @Test
    fun aServerThatCannotBeReadOffersARetry() {
        server.newsletters.refused = true
        open(waitFor = "Couldn't load subscriptions")
        compose.screenshot("subscriptions/error")
        server.newsletters.refused = false
        compose.onNodeWithText("Try again").performClick()
        compose.waitForText(GAZETTE)
    }

    @Test
    fun theFirstLoadSaysItIsLoading() {
        val gate = CompletableDeferred<Unit>()
        server.newsletters.gate = gate
        open(waitFor = "Loading subscriptions")
        compose.screenshot("subscriptions/loading")
        gate.complete(Unit)
        compose.waitForText(GAZETTE)
    }

    @Test
    fun aRowOpensThatNewslettersMailAndBackReturns() {
        open()
        compose.onNode(hasText(GAZETTE) and hasClickAction()).performClick()
        compose.waitForText("News from $GAZETTE")
        compose.screenshot("subscriptions/sender_mail")
        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitForNode(hasText("Unsubscribe") and hasClickAction())
    }

    @Test
    fun aRowWithoutASenderAddressOpensNothing() {
        server.newsletters.mail = listOf(FakeNewsletter("n1", "Choir notes", "", "2026-10-31", leavable = false))
        open(waitFor = "Choir notes")
        compose.onNodeWithText("Choir notes").performClick()
        compose.waitForIdle()
        compose.onNodeWithContentDescription("Back").assertDoesNotExist()
        compose.onNodeWithText("Choir notes").assertIsDisplayed()
    }

    @Test
    fun aPullAtTheTopShowsTheNewestRows() {
        fun newsletters(
            name: String,
            month: Int,
        ) = (1..14).map { FakeNewsletter("$name$it", "$name $it", "$name$it@example.org", "2026-$month-${29 - it}") }
        server.newsletters.mail = newsletters("Earlier", month = 10)
        open(waitFor = "Earlier 1")
        server.newsletters.mail = newsletters("Newer", month = 11) + server.newsletters.mail
        compose.onNodeWithText("Earlier 1").performTouchInput { swipeDown(startY = centerY, endY = centerY + 900f) }
        compose.waitForText("Newer 1")
        compose.onNodeWithText("Newer 1").assertIsDisplayed()
    }

    private fun themed(
        base: ThemeBase,
        shot: String,
        withBob: Boolean = false,
    ) {
        leftBefore()
        val theme = ThemeSettingsState(inMemoryChoice()).apply { select(ThemeChoice(base)) }
        open(SharedSettings(theme = theme), withBob = withBob)
        compose.screenshot(shot)
    }

    /** Ada left the chess club's list before the app started. */
    private fun leftBefore() {
        val key = SubscriptionKey.of("ada", "chess.example.org", "chess@example.com")
        Unsubscriptions(kept).apply { requesting(key) }.confirmed(key)
    }

    /** Signs in as Ada, and Bob [withBob], and opens Subscriptions from the sidebar, waiting for [waitFor]. */
    private fun open(
        settings: SharedSettings = SharedSettings(),
        fontScale: Float = 1f,
        waitFor: String = GAZETTE,
        withBob: Boolean = false,
    ) {
        val services = server.services(unsubscribed = kept, withBob = withBob)
        compose.show {
            val density = LocalDensity.current.density
            CompositionLocalProvider(
                LocalToday provides PinnedToday,
                LocalDensity provides Density(density, fontScale),
            ) {
                App(settings, services, MailBehaviorState())
            }
        }
        compose.waitForText("Welcome")
        compose.onNodeWithContentDescription("Open navigation").performClick()
        compose.onNodeWithText("Subscriptions", useUnmergedTree = true).performClick()
        compose.waitForText(waitFor)
        compose.waitForIdle()
    }

    private companion object {
        const val GAZETTE = "Hopper Gazette"

        /** Long enough for the toast to arrive and the row to crossfade, well inside its countdown. */
        const val SETTLE_MILLIS = 1_000L
        const val LEAVE_GAZETTE = "Unsubscribe from $GAZETTE"

        val NEWSLETTERS =
            listOf(
                FakeNewsletter("n1", GAZETTE, "gazette@example.com", "2026-10-31"),
                FakeNewsletter("n2", "The Analytical Engine Society Weekly Digest", "digest@example.com", "2026-10-29"),
                FakeNewsletter("n3", "Chess Club", "chess@example.com", "2026-10-18"),
                FakeNewsletter("n4", "", "updates@garden.example.com", "2026-10-02"),
                FakeNewsletter("n5", "Library notices", "library@example.org", "2026-09-12", leavable = false),
            )
    }
}
