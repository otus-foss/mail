package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_beach_access
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.ListStrip
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The inbox's strip while an account is out of office. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class OutOfOfficeStripTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var strips by mutableStateOf(emptyList<ListStrip>())

    @Test
    fun oneAccountAway() = shot("strip", ThemeBase.Otus)

    @Test
    fun oneAccountAwayInLight() = shot("strip_light", ThemeBase.Light)

    @Test
    fun oneAccountAwayInBlack() = shot("strip_black", ThemeBase.Black)

    @Test
    fun severalAccountsEachHaveTheirOwn() {
        show(listOf("Company A until Nov 13", "Studio B until I turn it off"))
        compose.screenshot("out_of_office/strips")
        compose.onAllNodesWithText("Turn off").onFirst().performClick()
        compose.onNodeWithText("Company A until Nov 13").assertDoesNotExist()
        compose.onNodeWithText("Studio B until I turn it off").assertExists()
    }

    @Test
    fun anEmptyInboxShowsItToo() {
        show(listOf(ONE), messages = emptyList())
        compose.screenshot("out_of_office/strip_empty_inbox")
    }

    @Test
    fun aStripThatArrivesShowsAboveTheFirstRow() {
        show(emptyList())
        compose.runOnIdle { strips = strips(listOf(ONE)) }
        compose.onNodeWithText(ONE).assertExists()
    }

    private fun shot(
        name: String,
        base: ThemeBase,
    ) {
        show(listOf(ONE), base)
        compose.screenshot("out_of_office/$name")
    }

    private fun show(
        texts: List<String>,
        base: ThemeBase = ThemeBase.Otus,
        messages: List<MailMessage> = ControlPanelFixtures.messages.take(2),
    ) {
        strips = strips(texts)
        compose.showPage(base) {
            InboxScreen(messages, context = inboxContext { strips = this@OutOfOfficeStripTest.strips })
        }
    }

    private fun strips(texts: List<String>): List<ListStrip> =
        texts.map { text ->
            ListStrip(text, text, Res.drawable.symbol_beach_access, "Turn off") {
                strips = strips.filterNot { it.id == text }
            }
        }

    private companion object {
        const val ONE = "Out of office until Nov 13"
    }
}
