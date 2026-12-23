package com.otusfoss.mail

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.settings.presentation.components.SettingSections
import com.otusfoss.core.settings.presentation.components.SettingsSectionSpec
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.components.BehaviorPages
import com.otusfoss.mail.feature.mailsettings.presentation.components.TemplatesRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.writingRows
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Undo send delay in Mail behavior's Writing section. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w360dp-h780dp-xxhdpi")
class UndoSendSettingTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theDelayDefaultsToFifteenSecondsAndCanBeTurnedOff() {
        val state = MailBehaviorState()
        compose.show {
            OtusTheme {
                Surface(Modifier.fillMaxSize(), color = OtusColors.bgRegular) {
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                    ) {
                        SettingSections(
                            listOf(
                                SettingsSectionSpec(
                                    "Writing",
                                    writingRows(state, BehaviorPages({}, {}, {}, {}, {}, TemplatesRow(0) {}, {})),
                                ),
                            ),
                        )
                    }
                }
            }
        }
        compose.onNodeWithText("15 seconds").performScrollTo().performClick()
        compose.screenshot("settings/undo_send")
        compose.onNodeWithText("Off").performClick()
        compose.waitForIdle()
        assertEquals(0, state.behavior.write.undoSendSeconds)
    }
}
