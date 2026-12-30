package com.otusfoss.mail

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The preview a held row opens, in each of its states. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class MailPreviewScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun shortTextInEveryTheme() =
        ThemeBase.entries.forEach { base -> capture("text_${base.name.lowercase()}", palette = palette(base)) }

    /** Robolectric draws no web page, so this holds the text that stands in until the page has drawn. */
    @Test
    fun html() = capture("html", previewHtml.subject)

    @Test
    fun offline() = capture("offline") { loadContent = { flowOf(null) } }

    @Test
    fun largeText() = capture("large_text", fontScale = 2f)

    @Test
    fun rightToLeft() {
        compose.show {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) { PreviewInbox() }
        }
        compose.hold(INVOICE)
        compose.screenshot("mail_preview/rtl")
    }

    private fun capture(
        name: String,
        subject: String = INVOICE,
        palette: OtusPalette = OtusPalette.Otus,
        fontScale: Float = 1f,
        read: ReadContextBuilder.() -> Unit = {},
    ) {
        // A fresh list for each theme, since the last one still shows its preview.
        compose.show {}
        compose.waitForIdle()
        compose.show { PreviewInbox(palette = palette, fontScale = fontScale, read = read) }
        compose.waitForIdle()
        compose.hold(subject)
        compose.screenshot("mail_preview/$name")
    }

    private companion object {
        const val INVOICE = "Invoice October"
    }
}
