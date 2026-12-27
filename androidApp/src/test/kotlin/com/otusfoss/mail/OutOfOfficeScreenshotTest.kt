package com.otusfoss.mail

import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.StorageState
import com.otusfoss.mail.feature.mailsettings.presentation.components.BehaviorPages
import com.otusfoss.mail.feature.mailsettings.presentation.components.OutOfOfficeRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.ReadingSources
import com.otusfoss.mail.feature.mailsettings.presentation.components.TemplatesRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.storageRow
import com.otusfoss.mail.feature.mailsettings.presentation.screens.MailBehaviorScreen
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import com.otusfoss.mail.feature.outofoffice.presentation.screens.OutOfOfficeReplyScreen
import com.otusfoss.mail.feature.outofoffice.presentation.screens.OutOfOfficeScreen
import com.otusfoss.mail.feature.outofoffice.presentation.summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings › Mail behavior › Out of office, as drawn, in every theme. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class OutOfOfficeScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun theWritingRow() {
        val scene = OutOfOfficeScene()
        scene.state.refresh()
        compose.showPage {
            val summary = scene.state.summary(scene.dates, OutOfOfficeScene.TODAY)
            val pages = BehaviorPages({}, {}, {}, {}, {}, TemplatesRow(0) {}, {}, OutOfOfficeRow(summary) {})
            val behavior = remember { MailBehaviorState() }
            val scope = rememberCoroutineScope()
            val sizes = remember { StorageState(behavior, { null }, {}, scope) }
            val reading = ReadingSources(DateModelStatus.Off, storageRow(sizes, emptyList(), pages.storage))
            MailBehaviorScreen(behavior, emptyList(), emptyList(), emptyList(), pages, reading, onBack = {})
        }
        compose.onNodeWithText("Company A until Nov 13").performScrollTo()
        compose.screenshot("out_of_office/settings_row")
    }

    @Test
    fun theAccounts() {
        val scene = OutOfOfficeScene()
        scene.state.refresh()
        compose.showPage {
            OutOfOfficeScreen(scene.state, scene.dates, {}) {}
        }
        compose.onNodeWithText("Until Nov 13").assertExists()
        compose.screenshot("out_of_office/accounts")
    }

    @Test
    fun aReplyWithoutAMessageCannotBeTurnedOn() {
        val scene = OutOfOfficeScene(OutOfOfficeReply())
        showReply(scene)
        compose.onNode(isToggleable()).assertIsNotEnabled()
        compose.screenshot("out_of_office/reply_empty")
        compose.onNode(hasSetTextAction()).performTextInput("I'm away")
        compose.onNode(isToggleable()).assertIsEnabled().performClick()
        compose.waitForIdle()
        assertEquals(OutOfOfficeReply(enabled = true, message = "I'm away"), scene.stored["a"])
    }

    @Test
    fun aReplyThatIsOn() {
        showReply(OutOfOfficeScene())
        compose.onNode(isToggleable()).assertIsOn()
        compose.screenshot("out_of_office/reply_on")
    }

    @Test
    fun aReplyThatIsOnInLight() {
        showReply(OutOfOfficeScene(), ThemeBase.Light)
        compose.screenshot("out_of_office/reply_on_light")
    }

    @Test
    fun aReplyThatIsOnInBlack() {
        showReply(OutOfOfficeScene(), ThemeBase.Black)
        compose.screenshot("out_of_office/reply_on_black")
    }

    @Test
    @Config(qualifiers = "ar-ldrtl-w412dp-h892dp-xxhdpi", fontScale = 1.5f)
    fun largeTextFromTheRight() {
        showReply(OutOfOfficeScene())
        compose.screenshot("out_of_office/reply_large_rtl")
    }

    @Test
    fun rulesThatWouldStopKeepTheSwitchOff() {
        val scene = OutOfOfficeScene(OutOfOfficeScene.AWAY.copy(enabled = false))
        scene.keepsRules = false
        showReply(scene)
        compose.onNodeWithText("Your folder rules would stop").assertExists()
        compose.onNode(isToggleable()).assertIsNotEnabled()
        compose.screenshot("out_of_office/reply_blocked")
    }

    @Test
    fun theDatesSheet() {
        val scene = OutOfOfficeScene()
        showReply(scene)
        compose.onNodeWithText("Dates").performClick()
        compose.onNodeWithText("Fri Oct 30 to Fri Nov 13").assertExists()
        compose.screenshot("out_of_office/dates")
        compose.onNodeWithText("Clear").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        val stored = requireNotNull(scene.stored["a"])
        assertEquals(listOf(null, null), listOf(stored.firstDay, stored.lastDay))
        compose.onNodeWithText("Until I turn it off").assertExists()
    }

    @Test
    fun doneWithoutAPickKeepsAnOpenEnd() {
        val open = OutOfOfficeScene.AWAY.copy(lastDay = null)
        val scene = OutOfOfficeScene(open)
        showReply(scene)
        compose.onNodeWithText("Dates").performClick()
        compose.onNodeWithText("Done").performClick()
        compose.waitForIdle()
        assertEquals(open, scene.stored["a"])
    }

    @Test
    fun aReplyThatCannotBeTurnedOnOffersRetry() {
        val scene = OutOfOfficeScene(OutOfOfficeScene.AWAY.copy(enabled = false))
        scene.fails = true
        showReply(scene)
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithText("Couldn't turn on the reply").assertExists()
        compose.onNode(isToggleable()).assertIsOff()
        assertFalse(requireNotNull(scene.stored["a"]).enabled)
        compose.screenshot("out_of_office/failure")
        scene.fails = false
        compose.onNodeWithText("Retry").performClick()
        compose.onNode(isToggleable()).assertIsOn()
        assertEquals(OutOfOfficeScene.AWAY, scene.stored["a"])
    }

    private fun showReply(
        scene: OutOfOfficeScene,
        base: ThemeBase = ThemeBase.Otus,
    ) {
        scene.state.refresh()
        compose.showPage(base, scene.toasts) {
            scene.state.accounts.firstOrNull()?.let {
                OutOfOfficeReplyScreen(
                    scene.state,
                    it,
                    scene.dates,
                    onBack = {},
                )
            }
        }
        compose.waitForIdle()
    }
}
