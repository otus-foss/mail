package com.otusfoss.mail

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import com.otusfoss.mail.feature.inbox.presentation.components.RestoredPlace
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import com.otusfoss.mail.feature.inbox.presentation.status
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Inbox after the system ended the app: a new process, whose lists are a page long, with the saved screen state. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class RestoredListTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var running by mutableStateOf(true)
    private var scrolled = true
    private var registry = SaveableStateRegistry(null) { true }
    private var length = ROWS

    @Test
    fun aListComesBackWhereItWasFarDown() {
        open()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(180)
        compose.waitForIdle()
        endProcess()
        compose.onNodeWithText("Subject 180").assertIsDisplayed()
        assertEquals("All the device has", ROWS, length)
    }

    @Test
    fun anOpenMailFarDownComesBack() {
        open()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(180)
        compose.onNodeWithText("Subject 180").performClick()
        compose.onNodeWithText("Reading Subject 180").assertIsDisplayed()
        endProcess()
        compose.onNodeWithText("Reading Subject 180").assertIsDisplayed()
    }

    @Test
    fun aListAtItsTopComesBackShort() {
        open()
        endProcess()
        compose.onNodeWithText("Subject 1").assertIsDisplayed()
        assertEquals(PAGE, length)
    }

    private fun open() {
        compose.show {
            // At the same place each time, since saved state is found by where it was composed.
            if (running) {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) { OtusTheme { Inbox() } }
            }
        }
        compose.waitForIdle()
    }

    private fun endProcess() {
        compose.runOnUiThread {
            registry = SaveableStateRegistry(registry.performSave()) { true }
            running = false
        }
        compose.waitForIdle()
        scrolled = false
        running = true
        compose.waitForIdle()
    }

    @Composable
    private fun Inbox() {
        val scope = rememberCoroutineScope()
        // The first process has scrolled through every row; the next ones start with a page.
        val feed = remember { InboxFeedState(PagedSource(whole = scrolled), scope) }
        RestoredPlace(feed.place)
        LaunchedEffect(feed) { feed.refresh() }
        val context = inboxContext { readView = ReadView { BasicText("Reading ${it.message.subject}") } }
        InboxScreen(feed.messages, status = feed.status(connected = true), context = context.copy(place = feed.place))
    }

    private inner class PagedSource(
        private var whole: Boolean,
    ) : MailSource {
        private val rows =
            (1..ROWS).map {
                ControlPanelFixtures.messages.first().copy(
                    id = "m$it",
                    emailId = "m$it",
                    subject = "Subject $it",
                )
            }

        override fun showWhole(
            scope: MailScope,
            query: MailQuery,
            on: Boolean,
        ) {
            whole = on
        }

        override suspend fun messages(scope: MailScope): InboxSnapshot {
            length = if (whole) ROWS else PAGE
            return InboxSnapshot(rows.take(length), hasMore = !whole)
        }

        override suspend fun cached(
            scope: MailScope,
            query: MailQuery,
        ): InboxSnapshot = messages(scope)
    }

    private companion object {
        const val ROWS = 200
        const val PAGE = 50
    }
}
