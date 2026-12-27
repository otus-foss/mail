package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.testing.FakeDrafts
import com.otusfoss.mail.testing.FakeScheduledSends
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A send time the From account can't hold is told apart from one whose limit has not loaded. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeSendTimeTest {
    private val me = MailSender("Ruby Stein", "ruby@example.org", "a1")

    private fun TestScope.state(maxDelay: Long?) =
        ComposeState(
            ComposeServices(
                FakeDrafts(listOf(me)),
                { _, _ -> emptyList() },
                FakeScheduledSends().also { it.maxDelay = maxDelay },
            ),
            backgroundScope,
            ComposeRequest.New(),
            ComposeOrigin("a1", listOf(ComposeAccount("a1", "Work")), emptyList(), now = { NOW }),
        )

    @Test
    fun aTimePastTheAccountsLimitIsTooLateOnlyOnceTheLimitIsKnown() =
        runTest {
            val state = state(maxDelay = 3_600)
            state.sendAt = LocalDateTime(2026, 10, 14, 9, 0)
            assertFalse(state.sendsTooLate, "The limit is still loading")

            state.loadIdentities()
            runCurrent()
            assertTrue(state.sendsTooLate)

            state.sendAt = LocalDateTime(2026, 10, 12, 9, 30)
            assertFalse(state.sendsTooLate)
        }

    @Test
    fun aLimitNobodyCouldAskForLeavesSendOnAndALimitOfZeroDoesNot() =
        runTest {
            val unasked = timed(maxDelay = null)
            assertFalse(unasked.sendsTooLate, "No line under the header")
            assertTrue(unasked.canSend)

            val refused = timed(maxDelay = 0)
            assertTrue(refused.sendsTooLate)
            assertFalse(refused.canSend)
            assertEquals(0, refused.maxDelaySeconds, "The line offers Remove time")
        }

    /** A loaded page with a recipient and a time set for tomorrow. */
    private fun TestScope.timed(maxDelay: Long?) =
        state(maxDelay).also {
            it.loadIdentities()
            runCurrent()
            it.recipients.type(RecipientField.To, "ada@example.org,")
            it.sendAt = LocalDateTime(2026, 10, 13, 9, 0)
        }

    private companion object {
        val NOW = LocalDateTime(2026, 10, 12, 9, 0)
    }
}
