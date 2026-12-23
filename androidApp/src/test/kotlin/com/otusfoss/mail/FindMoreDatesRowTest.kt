package com.otusfoss.mail

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.settings.presentation.components.PageRowSpec
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.presentation.components.BehaviorPages
import com.otusfoss.mail.feature.mailsettings.presentation.components.ReadingSources
import com.otusfoss.mail.feature.mailsettings.presentation.components.TemplatesRow
import com.otusfoss.mail.feature.mailsettings.presentation.screens.MailBehaviorScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Mail behavior › Find more dates, at every place its model's download can stand. */
@RunWith(RobolectricTestRunner::class)
class FindMoreDatesRowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val status = mutableStateOf<DateModelStatus>(DateModelStatus.Off)
    private val row get() = compose.onNode(hasText("Find more dates") and isToggleable())

    private fun show(read: ReadBehavior = ReadBehavior()): MailBehaviorState {
        val state = MailBehaviorState(initial = MailBehavior(read = read))
        compose.show {
            OtusTheme {
                MailBehaviorScreen(
                    state,
                    folderPills = emptyList(),
                    startPages = emptyList(),
                    moveFolders = emptyList(),
                    BehaviorPages({}, {}, {}, {}, {}, TemplatesRow(0) {}, {}),
                    ReadingSources(status.value, PageRowSpec("Storage", {})),
                    onBack = {},
                )
            }
        }
        row.performScrollTo()
        return state
    }

    /** Scrolls first, since a longer description grows the row past the end of the screen. */
    private fun assertSays(description: String) {
        compose
            .onNode(hasText("Find more dates") and hasText(description))
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun itIsOffAndSaysWhatItDownloads() {
        val state = show()

        row.assertIsOff()
        assertSays("Reads what people write, on this device. Downloads 13.2 MB")
        compose.screenshot("settings/find_more_dates_off")
        row.performClick()

        compose.runOnIdle { assertTrue(state.behavior.read.dateModel) }
    }

    @Test
    fun whileItIsOnItSaysHowTheDownloadStands() {
        val said =
            mapOf(
                DateModelStatus.Downloading(40) to "Downloading, 40%",
                DateModelStatus.Unfinished to "Download didn't finish. Otus tries again later on Wi-Fi",
                DateModelStatus.Ready to "Reads what people write, on this device",
            )
        show(ReadBehavior(dateModel = true))
        said.forEach { (now, description) ->
            compose.runOnIdle { status.value = now }
            compose.waitForIdle()

            row.assertIsOn()
            assertSays(description)
            compose.screenshot("settings/find_more_dates_${now::class.simpleName?.lowercase()}")
        }
    }

    @Test
    fun itWaitsForFindDatesInMail() {
        show(ReadBehavior(findDates = false, dateModel = true))

        row.assertIsNotEnabled()
        assertSays("Turn on Find dates in mail to use this")
        compose.screenshot("settings/find_more_dates_waiting")
        compose.onNode(hasText("Find dates in mail") and isToggleable()).performClick()

        row.assertIsEnabled()
    }
}
