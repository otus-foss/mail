package com.otusfoss.mail.core.newsletters.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.domain.UnsubscribeResult
import com.otusfoss.mail.core.newsletters.domain.Unsubscriber
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant

class UnsubscribeFlowTest {
    private val message =
        MailMessage(
            "ada/n1",
            MailSender("Shop", "news@shop.example.org"),
            "News",
            "",
            ReceivedAt("2026-12-01", "08:00"),
            MailLocation("Inbox", "Ada", "ada", "ada@example.org"),
            emailId = "n1",
        )
    private val key = SubscriptionKey.of("ada", null, "news@shop.example.org")
    private val oneClick = Unsubscribe(web = "https://shop.example.org/u", oneClick = true)

    private var result: UnsubscribeResult = UnsubscribeResult.Done
    private var requests = 0
    private val tasks = mutableListOf<suspend () -> Unit>()
    private val toasts = ToastState()
    private val kept = Unsubscriptions()
    private val opened = mutableListOf<String>()
    private val onceLeft = mutableListOf<String>()
    private val flow =
        UnsubscribeFlow(
            Unsubscriber { _, _ ->
                requests++
                result
            },
            kept,
            toasts,
            onLeft = { onceLeft += it.id },
            launch = tasks::add,
        )

    private fun unsubscribe(how: Unsubscribe = oneClick) = flow.unsubscribe(message, how, opened::add)

    /** The Undo toast closes without Undo, and the request it held back runs. */
    private suspend fun closeToast() {
        toasts.messages
            .last()
            .onClose
            ?.invoke()
        tasks.toList().also { tasks.clear() }.forEach { it() }
    }

    private fun left() = kept.left.value.covers(key, Instant.parse("2026-12-01T08:00:00Z"))

    @Test
    fun theListShowsAsLeftAtOnceAndGetsTheRequestWhenTheToastCloses() =
        runTest {
            unsubscribe()
            assertEquals(true to 0, left() to requests)
            closeToast()
            assertEquals(1, requests)
            assertEquals(true, left())
            assertEquals(setOf(key), kept.left.value.confirmed.keys)
            assertEquals(listOf(message.id), onceLeft)
        }

    @Test
    fun undoLeavesTheListSubscribed() {
        unsubscribe()
        toasts.messages
            .last()
            .action
            ?.onClick
            ?.invoke()
        assertEquals(false, left())
    }

    @Test
    fun aRefusedRequestAsksBeforeOpeningTheSendersPage() =
        runTest {
            result = UnsubscribeResult.OpenLink("https://shop.example.org/u")
            unsubscribe()
            closeToast()
            assertEquals("https://shop.example.org/u", flow.webPage)
            assertEquals(false, left())
            assertEquals(emptyList(), opened)
        }

    @Test
    fun aFailedRequestSaysSoAndStaysSubscribed() =
        runTest {
            result = UnsubscribeResult.Failed
            unsubscribe()
            closeToast()
            assertEquals("Couldn't unsubscribe. Try again.", toasts.messages.last().text)
            assertEquals(false, left())
            assertEquals(emptyList(), onceLeft)
            assertNull(flow.webPage)
        }

    @Test
    fun aListWithOnlyAWebPageOpensItAndStaysSubscribed() {
        unsubscribe(Unsubscribe(web = "http://shop.example.org/u"))
        assertEquals(listOf("http://shop.example.org/u"), opened)
        assertEquals(false, left())
        assertEquals(emptyList(), toasts.messages)
    }
}
