package com.otusfoss.mail

import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebView.HitTestResult
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.flow.flowOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWebView

/** Tapping and holding the links of an open mail, whose web view Robolectric leaves blank. */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [PaintedWebView::class])
class ReadLinksTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val opened = mutableListOf<String>()
    private val browser =
        object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }

    private val brief =
        mail(
            MailSender("Ruby K\u00F6nig", "ruby@companya.example"),
            "Brief for Q4",
            "<p>The brief is ready.</p><a href=\"$BRIEF\">docs.companya.example/brief/q4</a>",
        )
    private val longBrief = brief.copy(body = brief.body.replace(BRIEF, LONG_BRIEF))
    private val prints =
        mail(
            MailSender("Studio B", "hello@studio-b.example", brandDomain = "studio-b.example"),
            "New in the shop",
            "<p>Our winter prints are here:</p><a href=\"$PRINTS\">studio-b.example/prints</a>",
        )
    private val phishing =
        mail(
            MailSender("Company A Support", "support@signin24.example"),
            "Your mailbox is almost full",
            "<p>Your mailbox is at 98%.</p><a href=\"$SIGN_IN\">companya.example/login</a>",
        )

    private fun mail(
        sender: MailSender,
        subject: String,
        html: String,
    ): MailMessage = ReadViewFixtures.invoice.copy(sender = sender, subject = subject, body = html, preview = "")

    /** Opens [message], whose body is its HTML, and returns the web view that shows it. */
    private fun show(
        message: MailMessage,
        theme: ThemeBase = ThemeBase.Otus,
    ): WebView {
        val context =
            ReadViewFixtures.read(listOf(message)) {
                loadContent =
                    { flowOf(MessageContent("", truncated = false, MessageHtml(it.body, remoteContent = false))) }
            }
        compose.show {
            CompositionLocalProvider(LocalUriHandler provides browser) {
                OtusTheme(palette(theme)) {
                    ProvideTextStyle(panelTextStyle()) {
                        MessageScreen(message, ReadViewFixtures.actions(), context, onClose = {})
                    }
                }
            }
        }
        compose.withStatusBar()
        val root = compose.activity.window.decorView
        compose.waitFor { root.webView() != null }
        return checkNotNull(root.webView())
    }

    /** The address of the page's link as the web view reports it, with the page's mark. */
    private fun WebView.linkAddress(): String =
        checkNotNull(LINK.find(shadowOf(this).lastLoadDataWithBaseURL.data)).groupValues[1]

    private fun WebView.tapLink() {
        val view = this
        compose.runOnUiThread { webViewClient.shouldOverrideUrlLoading(view, TappedLink(linkAddress())) }
        compose.waitForIdle()
    }

    private fun WebView.holdLink() {
        val view = this
        val result =
            HitTestResult::class.java
                .getDeclaredConstructor()
                .apply { isAccessible = true }
                .newInstance()
        HitTestResult::class.java.getDeclaredMethod("setType", Int::class.java).invoke(result, ANCHOR)
        HitTestResult::class.java.getDeclaredMethod("setExtra", String::class.java).invoke(result, linkAddress())
        shadowOf(view).setHitTestResult(result)
        compose.runOnUiThread { shadowOf(view).onLongClickListener.onLongClick(view) }
        compose.waitForIdle()
    }

    @Test
    fun aTapOpensANormalLinkAtOnce() {
        show(brief).tapLink()
        compose.waitFor { opened.isNotEmpty() }
        assertEquals(listOf(BRIEF), opened)
        compose.onNodeWithText("Open link").assertDoesNotExist()
    }

    @Test
    fun aHoldShowsTheAddress() {
        show(brief).holdLink()
        compose.waitForText("Open link")
        compose.onNodeWithText(BRIEF).assertIsDisplayed()
        compose.screenshot("read/link_sheet")
        assertEquals(emptyList<String>(), opened)
        compose.onNodeWithText("Open link").performClick()
        compose.waitForIdle()
        assertEquals(listOf(BRIEF), opened)
        compose.onNodeWithText(BRIEF).assertDoesNotExist()
    }

    @Test
    fun aHoldInLight() {
        show(brief, ThemeBase.Light).holdLink()
        compose.waitForText("Open link")
        compose.screenshot("read/link_sheet_light")
    }

    @Test
    fun aHoldInBlack() {
        show(brief, ThemeBase.Black).holdLink()
        compose.waitForText("Open link")
        compose.screenshot("read/link_sheet_black")
    }

    @Test
    fun aLongAddressWraps() {
        show(longBrief).holdLink()
        compose.waitForText("Open link")
        compose.screenshot("read/link_sheet_long")
    }

    @Test
    fun aConfirmedSendersOwnAddressDoesNotWarn() {
        val page = show(prints)
        page.holdLink()
        compose.waitForText("Open link")
        compose.screenshot("read/link_sheet_newsletter")
        compose.onNode(hasText("Done") and hasClickAction()).performClick()
        compose.waitForIdle()
        page.tapLink()
        compose.waitFor { opened.isNotEmpty() }
        assertEquals(listOf(PRINTS), opened)
    }

    @Test
    fun aTapOnAMismatchedLinkWarnsFirst() {
        val page = show(phishing)
        page.tapLink()
        compose.waitForText("Don't open")
        compose.screenshot("read/link_warning")
        compose.onNodeWithText("Don't open").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Don't open").assertDoesNotExist()
        assertEquals(emptyList<String>(), opened)
        page.tapLink()
        compose.waitForText("Open anyway")
        compose.onNodeWithText("Open anyway").performClick()
        compose.waitForIdle()
        assertEquals(listOf(SIGN_IN), opened)
    }

    @Test
    fun aHoldOnAMismatchedLinkWarnsInLight() {
        show(phishing, ThemeBase.Light).holdLink()
        compose.waitForText("Don't open")
        compose.screenshot("read/link_warning_light")
    }

    @Test
    fun aHoldOnAMismatchedLinkWarnsInBlack() {
        show(phishing, ThemeBase.Black).holdLink()
        compose.waitForText("Don't open")
        compose.screenshot("read/link_warning_black")
    }

    private class TappedLink(
        private val url: String,
    ) : WebResourceRequest {
        override fun getUrl(): Uri = Uri.parse(url)

        override fun isForMainFrame() = true

        override fun isRedirect() = false

        override fun hasGesture() = true

        override fun getMethod() = "GET"

        override fun getRequestHeaders() = emptyMap<String, String>()
    }

    private companion object {
        const val ANCHOR = HitTestResult.SRC_ANCHOR_TYPE
        const val BRIEF = "https://docs.companya.example/brief/q4"
        const val LONG_BRIEF =
            "$BRIEF?version=12&view=print&section=dates&shared_by=ruby&token=9f2c71e0b84d4a63a1c5e7d20f6b8e39" +
                "&expires=2026-11-30T23:59:59Z&lang=en#page-2"
        const val PRINTS = "https://click.mail-stats.example/r/8842?to=prints"
        const val SIGN_IN = "https://companya.example.signin24.example/login?user=alex"
        val LINK = Regex("<a href=\"([^\"]+)\"")
    }
}

private fun View.webView(): WebView? =
    when (this) {
        is WebView -> this
        is ViewGroup -> (0 until childCount).firstNotNullOfOrNull { getChildAt(it).webView() }
        else -> null
    }

/** A web view that reports its paint, as a real one does soon after a load. Robolectric's draws nothing. */
@Implements(WebView::class)
class PaintedWebView : ShadowWebView() {
    @Implementation
    fun postVisualStateCallback(
        requestId: Long,
        callback: WebView.VisualStateCallback,
    ) {
        Handler(Looper.getMainLooper()).post { callback.onComplete(requestId) }
    }
}
