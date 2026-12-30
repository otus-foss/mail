package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.messages.domain.SendCancel
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Send-from list with enough addresses for a search, scrolled to its end, in the Light and Black themes. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class FromSearchScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val addresses = (1..10).map { "alias$it@companya.example" }

    @Test
    fun searchStaysAboveScrolledAddressesLight() = scrolledShot("compose_from_search_scrolled_light", ThemeBase.Light)

    @Test
    fun searchStaysAboveScrolledAddressesBlack() = scrolledShot("compose_from_search_scrolled_black", ThemeBase.Black)

    private fun scrolledShot(
        name: String,
        theme: ThemeBase,
    ) {
        open(theme)
        compose
            .onNode(
                hasContentDescription("Send from this@companya.example. Change") and hasClickAction(),
            ).performClick()
        compose.onNodeWithText("otus@rubylabs.design").performScrollTo()
        compose.onNodeWithText("Search 13 addresses").assertExists()
        compose.screenshot(name)
    }

    private fun open(theme: ThemeBase) {
        compose.show {
            OtusTheme(ThemeChoice(theme).palette) {
                val scope = rememberCoroutineScope()
                val state =
                    remember {
                        ComposeState(
                            ComposeServices(
                                TwoAccountDrafts(addresses),
                                { _, _ -> emptyList() },
                                NoScheduling(maxDelaySeconds = 0L),
                            ),
                            scope,
                            ComposeRequest.New(),
                            TwoAccountOrigin,
                            saveDelayMillis = 60_000,
                        )
                    }
                ComposeScreen(state, ActionBehavior(), listOf("this@companya.example"), NoExits, TemplatesState()) {}
            }
        }
        compose.waitForIdle()
    }
}
