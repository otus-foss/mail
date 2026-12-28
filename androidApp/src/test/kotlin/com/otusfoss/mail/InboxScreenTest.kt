package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RowFolder
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
class InboxScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun launchIsEmptyInboxAndSearchCanBeClearedAndClosed() {
        compose.onNodeWithText("Your inbox is empty").assertIsDisplayed()
        compose.screenshot("inbox/empty")
        compose.openSearch()
        compose.searchField().assertIsFocused().performTextInput("hello")
        compose.searchField().performImeAction()
        compose.onNodeWithText("Nothing to search yet").assertIsDisplayed()
        compose.screenshot("inbox/empty_search")
        compose.onNodeWithContentDescription("Clear search").performClick().assertDoesNotExist()
        compose.onNodeWithContentDescription("Back to inbox").performClick()
        compose.onNodeWithText("Your inbox is empty").assertIsDisplayed()
    }

    @Test
    fun searchTransitionCanReverseBeforeItFinishes() {
        // The launch animation covers the inbox and would take the first tap.
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithContentDescription("Search mail").performClick()
        compose.mainClock.advanceTimeBy(96)
        compose.searchField().assertExists()
        compose.back()
        compose.mainClock.advanceTimeBy(48)
        compose.onNodeWithContentDescription("Search mail").performSemanticsAction(SemanticsActions.OnClick) { it() }
        compose.mainClock.advanceTimeBy(320)
        compose.searchField().assertIsFocused()
        compose.onNodeWithContentDescription("Back to inbox").performClick()
        compose.mainClock.advanceTimeBy(320)
        compose.searchField().assertDoesNotExist()
        compose.onNodeWithContentDescription("Search mail").assertIsDisplayed()
        compose.mainClock.autoAdvance = true
    }

    @Test
    fun liveSearchFiltersFixturesAndResetRestoresList() {
        showFixtures()
        // The saved message's row marks its attachment and Read later, which its description says.
        compose
            .onNode(hasText("Design review") and hasContentDescription("Attachment. Read later.", substring = true))
            .assertIsDisplayed()
        compose.onNode(hasText("Weekend plans")).assertIsDisplayed()
        compose.screenshot("inbox/list")
        compose.openSearchResults()
        compose.searchField().performTextInput("prototype")
        // The bar stays with the field while the user types in it.
        compose.onNodeWithContentDescription("Show 1 mail").assertIsDisplayed()
        compose.onNodeWithText("Design review").assertIsDisplayed()
        compose.onNodeWithText("Weekend plans").assertDoesNotExist()
        compose.screenshot("inbox/search_results")
        compose.searchField().performTextReplacement("nothing matches")
        compose.onNodeWithText("No matching mail").assertIsDisplayed()
        compose.searchField().performImeAction()
        compose.onNodeWithText("Clear search and filters").performClick()
        compose.onNodeWithText("Weekend plans").assertIsDisplayed()
        compose.back()
        compose.onNodeWithContentDescription("Search mail").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp-mdpi")
    fun filterChoicesActuallyRestrictMessagesAtNarrowWidth() {
        showFixtures()
        compose.onNodeWithText("Unread").performClick().assertIsOn()
        compose.onNodeWithText("Weekend plans").assertDoesNotExist()
        compose.openSearch()
        compose
            .onNodeWithText("Has files")
            .performScrollTo()
            .performClick()
            .assertIsOn()
        compose.searchField().performImeAction()
        compose.onNodeWithText("Design review").assertIsDisplayed()
        compose.searchField().performTextInput("lake")
        compose.searchField().performImeAction()
        compose.onNodeWithText("No matching mail").assertIsDisplayed()
        compose.screenshot("inbox/narrow_filtered")
    }

    @Test
    fun aSearchWithoutMatchesIsNotFinalWhileMailLoads() {
        var status by mutableStateOf(InboxStatus(connected = true, loading = true))
        showFixtures { status }
        compose.openSearch()
        compose.searchField().performTextInput("nothing matches")
        compose.onNodeWithText("Searching mail").assertIsDisplayed()
        compose.onNodeWithText("No matching mail").assertDoesNotExist()
        compose.screenshot("search_room/searching")
        status = InboxStatus(connected = true)
        compose.onNodeWithText("No matching mail").assertIsDisplayed()
        compose.onNodeWithText("Searching mail").assertDoesNotExist()
        status = InboxStatus(connected = true, notice = "Couldn't reach Ada.")
        compose.onNodeWithText("No matching mail").assertDoesNotExist()
        compose.onNodeWithText("Couldn't reach Ada.").assertIsDisplayed()
        compose.screenshot("search_room/unreachable")
    }

    @Test
    fun searchResultsNameAnAccountThatDidNotAnswer() {
        showFixtures { InboxStatus(connected = true, notice = "Couldn't reach Ada.") }
        compose.openSearch()
        compose.searchField().performTextInput("nothing matches")
        compose.searchField().performImeAction()
        compose.waitForIdle()
        compose.onNodeWithText("Couldn't load mail").assertIsDisplayed()
        compose.onNodeWithText("No matching mail").assertDoesNotExist()
    }

    @Test
    fun theUnreadPillCountsOnlyTheUnreadMailAViewShows() {
        val unread = previewText.copy(attributes = previewText.attributes.copy(unread = true), conversation = null)
        val messages =
            listOf("Invoice", "Lunch", "Notes").mapIndexed { index, subject ->
                unread.copy(id = "$index", emailId = "$index", subject = subject, body = "")
            }
        compose.show {
            OtusTheme {
                InboxScreen(messages, context = inboxContext { defaultSearch = InboxSearch(query = "invoice") })
            }
        }
        compose.onNode(hasText("Unread") and hasText("1")).assertIsDisplayed()
    }

    @Test
    fun searchInputSurvivesActivityRecreation() {
        compose.openSearchResults()
        compose.searchField().performTextInput("saved query")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("saved query").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back to inbox").performClick()
        compose.onNodeWithText("Your inbox is empty").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w320dp-h480dp-mdpi")
    fun emptySearchRemainsUsableWithLargeTextAndLimitedHeight() {
        compose.show {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
                OtusTheme { InboxScreen(emptyList(), context = inboxContext()) }
            }
        }
        compose.openSearchResults()
        compose.searchField().performTextInput("hello")
        compose.searchField().performImeAction()
        compose.onNodeWithText("Clear search and filters").performScrollTo().performClick()
        compose.onNodeWithContentDescription("Clear search").assertDoesNotExist()
        compose.screenshot("inbox/large_text_empty")
    }

    private fun showFixtures(status: () -> InboxStatus = { InboxStatus() }) {
        val messages =
            listOf(
                MailMessage(
                    "alex",
                    MailSender("Alex", "alex@example.com"),
                    "Design review",
                    "The prototype is ready",
                    ReceivedAt("2026-10-03", "10:30"),
                    MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox),
                    MailAttributes(unread = true, attachments = listOf("draft.pdf")),
                    labels = listOf(RowFolder("later", "Read later", readLater = true)),
                ),
                MailMessage(
                    "sam",
                    MailSender("Sam", "sam@example.com"),
                    "Weekend plans",
                    "A walk by the lake",
                    ReceivedAt("2026-10-02", "09:00"),
                    MailLocation("Inbox", "Personal", mailboxRole = MailboxRole.Inbox),
                ),
            )
        compose.show {
            // The rows' dates read the same in every year the screenshots are compared.
            CompositionLocalProvider(LocalToday provides PinnedToday) {
                OtusTheme { InboxScreen(messages, status = status(), context = inboxContext()) }
            }
        }
    }
}
