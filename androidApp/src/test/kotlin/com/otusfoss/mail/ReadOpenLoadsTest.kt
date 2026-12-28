package com.otusfoss.mail

import android.webkit.WebView
import androidx.compose.material.ProvideTextStyle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.typography.panelTextStyle
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.ConversationPages
import com.otusfoss.mail.feature.read.domain.Deliveries
import com.otusfoss.mail.feature.read.domain.FailedDelivery
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import com.otusfoss.mail.feature.read.presentation.ReadFolders
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadSender
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.screens.MessageScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowWebView

/**
 * How often an opened HTML message loads its page. Each load builds a new web view and lays the
 * mail out again, so a message should load once, however its header, bar, strips, known people,
 * and conversation arrive, and however its strips change afterwards.
 */
@RunWith(RobolectricTestRunner::class)
@Config(shadows = [CountingWebView::class])
class ReadOpenLoadsTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures

    @Before
    fun reset() {
        CountingWebView.loads.clear()
        CountingWebView.paints.clear()
    }

    /** Opens [row] with [pages] and each body from [content], all arriving late, as from a server. */
    private fun open(
        row: MailMessage,
        pages: List<MailMessage> = listOf(row),
        setup: ReadContextBuilder.() -> Unit = {},
        content: (MailMessage) -> MessageContent,
    ) {
        val context =
            fixtures.read(pages) {
                this.pages =
                    ConversationMessages {
                        delay(PAGES_MILLIS)
                        ConversationPages(pages, complete = true)
                    }
                privacy =
                    ReadPrivacy(
                        { RemoteImages.Known },
                        allowed = { emptyList() },
                        known =
                            KnownPeople {
                                delay(KNOWN_MILLIS)
                                emptySet()
                            },
                        allowSender = {},
                    )
                loadContent = { message ->
                    flow {
                        delay(BODY_MILLIS)
                        emit(content(message))
                    }
                }
                setup()
            }
        compose.show {
            OtusTheme {
                ProvideTextStyle(panelTextStyle()) {
                    MessageScreen(row, fixtures.actions(), context, onClose = {})
                }
            }
        }
        compose.waitFor { CountingWebView.loads.isNotEmpty() }
        compose.settlePages()
    }

    /** As a rotation does: the screen goes and comes back with what it saved, and loads its pages anew. */
    @Test
    fun aRecreatedScreenReturnsToThePageItShowed() {
        var shown by mutableStateOf(true)
        val context =
            fixtures.read(fixtures.thread) {
                pages =
                    ConversationMessages {
                        delay(PAGES_MILLIS)
                        ConversationPages(fixtures.thread, complete = true)
                    }
            }
        compose.show {
            val saved = rememberSaveableStateHolder()
            if (shown) {
                saved.SaveableStateProvider("read") {
                    OtusTheme {
                        ProvideTextStyle(panelTextStyle()) {
                            MessageScreen(fixtures.threadRow, fixtures.actions(), context, onClose = {})
                        }
                    }
                }
            }
        }
        compose.waitForShown("6 messages").performClick()
        compose.onNode(hasText("Radia Perlman", substring = true) and isSelectable()).performClick()
        compose.waitForShown("4 of 6")

        compose.runOnUiThread { shown = false }
        compose.waitForIdle()
        compose.runOnUiThread { shown = true }

        compose.waitForShown("4 of 6")
    }

    private fun tap(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.settlePages()
    }

    private fun loadsOf(marker: String): Int = CountingWebView.loads.count { marker in it }

    @Test
    fun aNewsletterWithBlockedImagesLoadsOnce() {
        open(fixtures.digest, content = fixtures::content)
        assertEquals("Loads of the digest's page", 1, loadsOf("Your weekly digest"))
    }

    @Test
    fun anHtmlMessageWithFilesLoadsOnce() {
        open(fixtures.invoice) {
            MessageContent(
                it.body,
                truncated = false,
                html = MessageHtml("<p>The invoice for October</p>", remoteContent = false),
                attachments = fixtures.attachments,
            )
        }
        assertEquals("Loads of the invoice's page", 1, loadsOf("The invoice for October"))
    }

    @Test
    fun aReplyInAConversationLoadsOnce() {
        open(fixtures.threadRow, fixtures.thread) {
            when (it.id) {
                "g" -> MessageContent(it.body, truncated = false, html = MessageHtml(REPLY, false))
                else -> fixtures.content(it)
            }
        }
        assertEquals("Loads of the reply's page", 1, loadsOf("Thursday at 10 works"))
    }

    @Test
    fun openingAndClosingTheFilesKeepsTheLoadedPage() {
        open(fixtures.digest) { fixtures.content(it).copy(attachments = fixtures.attachments) }
        repeat(2) { tap("3 files") }
        assertEquals("Loads of the digest's page", 1, loadsOf("Your weekly digest"))
    }

    @Test
    fun anItemThatArrivesLaterKeepsTheLoadedPage() {
        val failed = CompletableDeferred<List<FailedDelivery>>()
        val sent = fixtures.digest.copy(location = fixtures.digest.location.copy(mailboxIds = setOf("se")))
        open(sent, setup = { sentWith(Deliveries { failed.await() }) }, content = fixtures::content)
        failed.complete(listOf(FailedDelivery(sent.to.first().address, reply = null)))
        compose.settlePages()
        compose.onNodeWithText("Not delivered to Alex Doe").assertIsDisplayed()
        assertEquals("Loads of the digest's page", 1, loadsOf("Your weekly digest"))
    }

    @Test
    fun anHtmlMailCutShortSaysSoOverItsText() {
        open(fixtures.digest) {
            val html = MessageHtml("<p>Your weekly digest</p>", remoteContent = false, truncated = true)
            MessageContent(it.body, truncated = true, html = html)
        }
        compose.onNodeWithText("Only the start of this message was loaded.").assertIsDisplayed()
    }

    @Test
    fun thePreviewStaysUntilTheWebViewHasDrawnThePage() {
        open(fixtures.digest.copy(preview = PREVIEW), content = fixtures::content)
        compose.onNodeWithText(PREVIEW).assertIsDisplayed()

        compose.runOnUiThread { CountingWebView.paints.forEach(Runnable::run) }
        compose.settlePages()

        compose.onNodeWithText(PREVIEW).assertDoesNotExist()
    }

    /** The message is in Sent, whose pages report the recipients that [deliveries] says were not reached. */
    private fun ReadContextBuilder.sentWith(deliveries: Deliveries) {
        val sentFolder = MessageFolder("se", listOf("Sent"), role = MailboxRole.Sent)
        folders = ReadFolders(of = { listOf(sentFolder) }, newFolder = null)
        services =
            ReadServices(
                newsletters = null,
                headers = null,
                edits = null,
                person = null,
                files = ReadFiles(downloads = null, saved = null, printer = null),
                categories = null,
                sender = ReadSender(blocks = null),
                deliveries = deliveries,
            )
    }

    private companion object {
        const val BODY_MILLIS = 40L
        const val PAGES_MILLIS = 150L
        const val KNOWN_MILLIS = 250L
        const val PREVIEW = "Five stories from the week."
        const val REPLY =
            "<div>Thursday at 10 works for me.</div><div class=\"gmail_quote\">" +
                "<div>On 10 Oct 2026, Margaret Knuth &lt;margaret@legal.example&gt; wrote:</div>" +
                "<blockquote>Two waves work, but the EU wave needs more lead time.</blockquote></div>"
    }
}

/** A web view that keeps every document it was told to load, in order, and each wait for a paint. */
@Implements(WebView::class)
class CountingWebView : ShadowWebView() {
    @Implementation
    override fun loadDataWithBaseURL(
        baseUrl: String?,
        data: String?,
        mimeType: String?,
        encoding: String?,
        historyUrl: String?,
    ) {
        loads += data.orEmpty()
        super.loadDataWithBaseURL(baseUrl, data, mimeType, encoding, historyUrl)
    }

    @Implementation
    fun postVisualStateCallback(
        requestId: Long,
        callback: WebView.VisualStateCallback,
    ) {
        paints += Runnable { callback.onComplete(requestId) }
    }

    companion object {
        val loads = mutableListOf<String>()
        val paints = mutableListOf<Runnable>()
    }
}
