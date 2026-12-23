package com.otusfoss.mail

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MessageContent
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.flow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Forward from the Read view before the message's body has arrived. */
@RunWith(RobolectricTestRunner::class)
class ReadForwardTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val fixtures = ReadViewFixtures
    private val pdf = MailAttachment("plan.pdf", "application/pdf", 245_760, "pdf")
    private val loaded = MessageContent("The whole text.", truncated = false, html = null, attachments = listOf(pdf))
    private val opened = mutableListOf<ComposeRequest>()

    /** Opens the invoice, whose body loads with [load], once per request for it. */
    private fun show(load: suspend () -> MessageContent?) {
        val context =
            fixtures.read(listOf(fixtures.invoice)) {
                loadContent = { flow { emit(load()) } }
                onCompose = { opened += it }
            }
        compose.showRead(fixtures.invoice, fixtures.actions(), context, emptySet())
        compose.waitForIdle()
    }

    private fun forward() {
        compose.onNodeWithContentDescription("More actions").performClick()
        compose.onNodeWithText("Forward").performClick()
        compose.waitForIdle()
    }

    private fun forwarded() = opened.filterIsInstance<ComposeRequest.Forward>()

    @Test
    fun itWaitsForTheBodyAndOpensOnce() {
        val body = CompletableDeferred<MessageContent>()
        show { body.await() }
        forward()
        forward()
        assertTrue("Nothing opens without the files", opened.isEmpty())

        body.complete(loaded)
        compose.waitFor { opened.isNotEmpty() }
        compose.waitForIdle()
        val request = forwarded().single()
        assertEquals(listOf(pdf), request.files)
        assertEquals("The whole text.", request.original.body)
    }

    @Test
    fun aLoadThatFailedIsTriedAgain() {
        var loads = 0
        show { loaded.takeIf { ++loads > 1 } }
        forward()
        compose.waitFor { opened.isNotEmpty() }
        assertEquals(listOf(pdf), forwarded().single().files)
    }

    @Test
    fun aBodyThatNeverLoadsStillForwardsAsCutShort() {
        show { null }
        forward()
        compose.waitFor { opened.isNotEmpty() }
        val request = forwarded().single()
        assertTrue(request.original.bodyTruncated)
        assertTrue(request.files.isEmpty())
    }
}
