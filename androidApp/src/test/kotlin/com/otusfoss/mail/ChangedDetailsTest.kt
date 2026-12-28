package com.otusfoss.mail

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.text.TextLayoutResult
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.colors.ThemeChoice
import com.otusfoss.mail.app.App
import com.otusfoss.mail.app.SharedSettings
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ChangedDetailsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun dark() = exercise(ThemeBase.Otus, "dark")

    @Test fun light() = exercise(ThemeBase.Light, "light")

    @Test fun settingsLight() = settings(ThemeBase.Light, "light")

    @Test fun settingsDark() = settings(ThemeBase.Otus, "dark")

    private fun settings(
        theme: ThemeBase,
        suffix: String,
    ) {
        val prefs = SharedSettings()
        prefs.theme.select(ThemeChoice(theme))
        val behavior = MailBehaviorState()
        compose.show { App(prefs, FakeFolderServer().services(), behavior) }
        compose.openSettings("Mail behavior")
        compose.onNodeWithText("Find dates in mail").performScrollTo()
        compose.onNodeWithText("Show outdated details").performClick()
        compose.runOnIdle { assertTrue(behavior.behavior.read.showChanges) }
        compose.screenshot("settings/changed_$suffix")
    }

    private fun exercise(
        theme: ThemeBase,
        suffix: String,
    ) {
        val fixtures = ReadViewFixtures
        val old =
            fixtures.thread[1].copy(
                id = "original",
                emailId = "original",
                sender = MailSender("Ruby Stein", "ruby@example.org", brandDomain = "example.org"),
                body = "Your flight departs at 14:30.",
                subject = "Flight to Lisbon",
                received = ReceivedAt("2026-10-17", "12:10"),
                messageIds = listOf("first"),
            )
        val latest =
            old.copy(
                id = "later",
                emailId = "later",
                body = "Your flight has been rescheduled from 14:30 to 16:45.",
                references = listOf("first"),
                messageIds = listOf("second"),
                received = ReceivedAt("2026-10-17", "12:44"),
            )
        val row = latest.copy(conversation = checkNotNull(fixtures.threadRow.conversation).copy(messageCount = 2))
        val read =
            fixtures.read(listOf(latest, old)) {
                display = ReadDisplay({ false }, display.today, showChanges = { true })
            }
        compose.showRead(row, fixtures.actions(), read, palette(theme))
        compose.waitForShown("2 messages")
        compose.onNodeWithText(latest.body).performTouchInput { swipeLeft() }
        compose.waitForShown("1 of 2")
        val node = compose.onNodeWithText(old.body)
        val layouts = mutableListOf<TextLayoutResult>()
        compose.waitUntil(5000) {
            layouts.clear()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            layouts
                .single()
                .layoutInput.text
                .getLinkAnnotations(0, old.body.length)
                .isNotEmpty()
        }
        compose.screenshot("read/changed_old_$suffix")
        val point = layouts.single().getBoundingBox(old.body.indexOf(':')).center
        node.performTouchInput { click(point) }
        compose.waitForShown("Open email")
        compose.waitForShown(latest.body)
        compose.screenshot("read/changed_source_$suffix")
        compose.onNodeWithText("Open email").performClick()
        compose.waitForShown("2 messages")
        compose.waitForShown(latest.body)
    }
}
