package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.app.lostMessages
import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.SendFailure
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.compose.domain.OutboxServer
import com.otusfoss.mail.testing.DAY_FIRST
import com.otusfoss.mail.testing.OutgoingMailFixture
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

/** Mail that waits when its account is removed is counted first, and never called sent afterwards. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class RemovedAccountMailTest : OutgoingMailFixture() {
    private fun TestScope.outbox() =
        MailOutbox(
            null,
            OutboxServer(sender, checker, scheduled),
            now = { NOW + testScheduler.currentTime.milliseconds },
        )

    private fun TestScope.outgoing(outbox: MailOutbox): OutgoingMail {
        backgroundScope.launch { outbox.followRemovals(toasts) }
        return OutgoingMail(backgroundScope, toasts, scheduled, outbox, { DAY_FIRST }) { hold }
    }

    @Test
    fun mailThatWaitsForTheNetworkLeavesWithItsToast() =
        runTest {
            failure = SendFailure.Mail(MailFailure.Unreachable)
            val outbox = outbox()
            outgoing(outbox).send(message)
            advanceTimeBy(HOLD + 1)
            runCurrent()
            val waiting = toasts.messages.single()
            assertEquals("Will send when online", waiting.text)
            assertEquals(1, outbox.unsentCount("a1"))

            outbox.forget("a1")
            runCurrent()
            assertTrue(toasts.messages.isEmpty(), "Nothing waits any more")
            failure = null
            assertNotNull(waiting.action).onClick()
            runCurrent()
            assertTrue(toasts.messages.isEmpty(), "A dropped message was not sent")
        }

    @Test
    fun mailStillHeldOnTheDeviceIsNotCalledSentOnceItsTimeIsUp() =
        runTest {
            val outbox = outbox()
            outgoing(outbox).send(message)
            runCurrent()
            outbox.forget("a1")
            advanceTimeBy(HOLD * 2)
            runCurrent()
            assertTrue(runs.isEmpty())
            assertTrue(toasts.messages.isEmpty())
        }

    @Test
    fun mailTheServerHoldsIsNotLost() =
        runTest {
            serverDelaySeconds = 60
            val outbox = outbox()
            outgoing(outbox).send(message)
            runCurrent()
            assertEquals(0, outbox.unsentCount("a1"))
        }

    @Test
    fun theQuestionBeforeRemovingCountsWhatIsLost() {
        assertNull(lostMessages(0))
        assertEquals("1 unsent message will be lost.", lostMessages(1))
        assertEquals("2 unsent messages will be lost.", lostMessages(2))
    }
}
