package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.testing.FakeDrafts
import com.otusfoss.mail.testing.FakeScheduledSends
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** A send time the From account can't hold is told apart from one whose limit has not loaded. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeSendTimeTest {
    private fun TestScope.state(maxDelay: Long) =
        ComposeState(
            ComposeServices(
                FakeDrafts(),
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

    private companion object {
        val NOW = LocalDateTime(2026, 10, 12, 9, 0)
    }
}
