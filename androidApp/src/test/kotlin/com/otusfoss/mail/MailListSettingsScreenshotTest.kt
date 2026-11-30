package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.mail.core.settings.domain.DateStyle
import com.otusfoss.mail.core.settings.domain.ListBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.core.settings.domain.PreviewLines
import com.otusfoss.mail.core.settings.domain.RowSize
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Settings › Appearance › Mail list, with its row preview, and the sheets its rows open. */
@RunWith(RobolectricTestRunner::class)
class MailListSettingsScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val behavior = MailBehaviorState()

    @Test
    fun defaultPage() {
        compose.showSettingsPage(behavior, "Appearance", "Mail list")
        compose.screenshot("settings/mail_list")
    }

    @Test
    fun compactWithTwoPreviewLinesAndNoSender() {
        val layout =
            MailListLayout(
                size = RowSize.Compact,
                preview = PreviewLines.Two,
                showSender = false,
                dateStyle = DateStyle.RelativeMonths,
            )
        val changed = MailBehaviorState(initial = MailBehavior(list = ListBehavior(layout = layout)))
        compose.showSettingsPage(changed, "Appearance", "Mail list")
        compose.screenshot("settings/mail_list_compact")
    }

    /** The Date style sheet is left out: its examples name dates relative to the real today. */
    @Test
    fun previewSheet() {
        compose.showSettingsPage(behavior, "Appearance", "Mail list", "Preview")
        compose.screenshot("settings/mail_list_preview_sheet")
    }
}
