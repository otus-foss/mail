package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.mail.MailFailure
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** A save the server refuses after Write closed tells the user once, and only then. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeUnsavedTest {
    private val told = mutableListOf<Boolean>()

    private fun TestScope.state(
        drafts: DraftRepository,
        request: ComposeRequest = ComposeRequest.New(),
    ) = ComposeState(
        ComposeServices(drafts, { _, _ -> emptyList() }),
        backgroundScope,
        request,
        ComposeOrigin("a1", listOf(ComposeAccount("a1", "Work")), listOf("me@example.com")),
        saveDelayMillis = 1_000L,
        onUnsaved = { kept -> told += kept },
    )

    /** A server that refuses with [why], beside a device that keeps what it is given. */
    private fun refusing(why: DraftFailure): DraftRepository {
        val server = FakeDrafts().apply { failure = why }
        return object : DraftRepository by server {
            override suspend fun keep(draft: Draft) = "device-1"
        }
    }

    @Test
    fun aRefusedDraftOfAClosedPageIsKeptAndSaidOnce() =
        runTest {
            val state = state(refusing(DraftFailure.Mail(MailFailure.ServerProblem)))
            state.edit { it.copy(body = "Noon?") }
            advanceTimeBy(1_001)
            assertEquals(emptyList(), told)

            state.close()
            runCurrent()
            state.close()
            runCurrent()
            assertEquals(listOf(true), told)
            assertEquals(
                "device-1",
                state
                    .reopeningSaved()
                    .copies
                    .last()
                    .emailId,
            )
        }

    @Test
    fun aDraftNoFolderCanHoldOpensAgainWithItsTextAndIsSaidAgainOnTheNextClose() =
        runTest {
            val drafts = refusing(DraftFailure.NoDraftsFolder)
            val state = state(drafts)
            state.edit { it.copy(body = "Noon?") }
            state.close()
            runCurrent()

            val again = state(drafts, state.reopeningSaved())
            assertEquals("Noon?", again.draft.body)
            again.close()
            runCurrent()
            assertEquals(listOf(false, false), told)
        }

    @Test
    fun aDiscardedOrUnwrittenDraftSaysNothing() =
        runTest {
            val drafts = refusing(DraftFailure.Mail(MailFailure.ServerProblem))
            state(drafts).close()
            val discarded = state(drafts)
            discarded.edit { it.copy(body = "Noon?") }
            discarded.discard()
            discarded.close()
            runCurrent()
            assertEquals(emptyList(), told)
        }
}
