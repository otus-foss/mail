package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The writing panel's buttons stay whole beside an address that is too long for its pill. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class ComposeLongAddressTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun severalPeople() {
        open()
        compose.onNodeWithContentDescription("To").performTextInput(PEOPLE)
        compose.onNodeWithContentDescription("Write your message").performClick()
        assertButtonsWhole()
        compose.screenshot("compose/long_address")
    }

    @Test
    @Config(qualifiers = "w360dp-h780dp-xxhdpi", fontScale = 2f)
    fun largeText() {
        open()
        assertButtonsWhole()
        compose.screenshot("compose/long_address_large_text")
    }

    private fun assertButtonsWhole() {
        button("Add Cc").assertIsDisplayed()
        val address = bounds("Send from $ADDRESS. Change")
        val copies = bounds("Add Cc")
        assertTrue("$copies is after $address", copies.left >= address.right)
        assertTrue("$copies is before ⋯", copies.right <= bounds("More options").left)
    }

    private fun button(label: String) = compose.onNode(hasContentDescription(label) and hasClickAction())

    private fun bounds(label: String) = button(label).fetchSemanticsNode().boundsInRoot

    private fun open() {
        compose.show {
            OtusTheme {
                val scope = rememberCoroutineScope()
                val services =
                    ComposeServices(
                        TwoAccountDrafts(listOf(ADDRESS)),
                        { _, _ -> emptyList() },
                        NoScheduling(maxDelaySeconds = 0L),
                    )
                val state =
                    remember { ComposeState(services, scope, ComposeRequest.New(), ORIGIN, saveDelayMillis = 60_000) }
                ComposeScreen(state, ActionBehavior(), listOf(ADDRESS), NoExits, TemplatesState()) {}
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val ADDRESS = "alexandra.rivera.montgomery@customers.companya.example"
        const val PEOPLE = "grace@example.com, ada@example.com, margaret@example.com, radia@example.com,"
        val ORIGIN =
            ComposeOrigin(
                "a1",
                listOf(ComposeAccount("a1", "Company A")),
                listOf(ADDRESS),
                recentFrom = listOf(ADDRESS),
            )
    }
}
