package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performTextInput
import com.otusfoss.core.designsystem.shared.pages.components.BottomClearance
import com.otusfoss.core.designsystem.shared.pages.components.LocalBottomClearance
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The people suggested while typing in To: more than fit, in a list that ends above the formatting bar. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h924dp-xxhdpi")
class ComposeSuggestionsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun dark() = capture("suggestions", OtusPalette.Otus)

    @Test
    fun light() = capture("suggestions_light", ThemeChoice(ThemeBase.Light).palette)

    private fun capture(
        name: String,
        palette: OtusPalette,
    ) {
        compose.show {
            OtusTheme(palette) {
                CompositionLocalProvider(LocalBottomClearance provides remember { BottomClearance() }) {
                    val scope = rememberCoroutineScope()
                    val services = ComposeServices(TwoAccountDrafts(), { _, _ -> people })
                    val state =
                        remember {
                            ComposeState(
                                services,
                                scope,
                                ComposeRequest.New(),
                                TwoAccountOrigin,
                                saveDelayMillis = 60_000,
                            )
                        }
                    ComposeScreen(state, ActionBehavior(), emptyList(), NoExits, TemplatesState()) {}
                }
            }
        }
        compose.withStatusBar()
        compose.withKeyboard()
        compose.onNodeWithContentDescription("To").performTextInput("bir")
        compose.waitForText("Birgit Kern")
        compose.screenshot("compose/$name")
    }

    private val people =
        listOf(
            "Birgit Kern",
            "Birte Lang",
            "Birk Hansen",
            "Birger Olsen",
            "Birthe Madsen",
            "Birkental Library",
            "Bird Watchers Birkental",
            "Birgit Sommer",
            "Birte Holm",
            "Birk Winter",
        ).map { MailSender(it, "${it.lowercase().replace(' ', '.')}@example.org") }
}
