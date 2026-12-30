package com.otusfoss.mail

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.CustomTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.core.settings.presentation.ThemeSettingsState
import com.otusfoss.core.storage.inMemoryChoice
import com.otusfoss.mail.feature.theme.presentation.screens.MailThemeScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Moves the slider under "Colors from one hue", which unfolds what can be done with the set. */
internal fun ComposeTestRule.pickHue() {
    onNodeWithContentDescription("Base hue").performSemanticsAction(SemanticsActions.SetProgress) { it(HUE) }
    waitForIdle()
}

private const val HUE = 265f

/** Settings › Appearance › Theme: the page, a hard-to-read accent's warning, and a set tried from one hue. */
@RunWith(RobolectricTestRunner::class)
class MailThemeScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun show(choice: ThemeChoice = ThemeChoice()) {
        val theme = ThemeSettingsState(inMemoryChoice()).apply { select(choice) }
        compose.show { OtusTheme(theme.palette) { MailThemeScreen(theme, onBack = {}) } }
        compose.waitForIdle()
    }

    @Test
    fun defaultPage() {
        show()
        compose.screenshot("settings/theme")
    }

    @Test
    fun aDarkAccentWarnsOfLowContrast() {
        show(darkAccent)
        compose.onNode(hasText("Low contrast", substring = true)).performScrollTo()
        compose.screenshot("settings/theme_low_contrast")
    }

    @Test
    fun aLightSetFromOneHueIsPreviewed() {
        show()
        compose.pickHue()
        compose.onNode(hasText("Light mode") and isSelectable()).performScrollTo().performClick()
        compose.screenshot("settings/theme_ramp_light")
    }

    @Test
    fun aSetFromOneHueCanBeShuffledOrApplied() {
        show()
        compose.pickHue()
        compose.screenshot("settings/theme_ramp")
    }

    @Test
    fun aFixMakesTheThemeReadable() {
        show(darkAccent)
        compose.onNodeWithText("Fix").performClick()
        compose.onNode(hasText("Low contrast", substring = true)).assertDoesNotExist()
    }

    @Test
    fun theLightThemeWithItsColors() {
        show(ThemeChoice(ThemeBase.Light))
        compose.onNodeWithText("Customize colors").performScrollTo().performClick()
        compose.onNodeWithText("Muted text").performScrollTo()
        compose.screenshot("settings/theme_colors_light")
    }

    private companion object {
        val darkAccent =
            ThemeChoice(
                customThemes = listOf(CustomTheme(id = 1, base = ThemeBase.Otus, accent = Color(0xFF2A2F3A))),
                customId = 1,
            )
    }
}
