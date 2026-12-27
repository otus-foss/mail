package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The From identity's Bcc goes into a new draft, leaves with its identity, and counts as unwritten. */
@OptIn(ExperimentalCoroutinesApi::class)
class ComposeIdentityBccTest {
    private val archive = MailSender("", "archive@example.com")
    private val crm = MailSender("", "crm@example.com")
    private val work = SendIdentity("w", MailSender("Me", "me@example.com", "a1"), bcc = listOf(archive))
    private val sales = SendIdentity("s", MailSender("Me", "sales@example.com", "a1"), bcc = listOf(crm))

    private fun TestScope.state(
        drafts: FakeDrafts,
        request: ComposeRequest = ComposeRequest.New(),
    ) = ComposeState(
        ComposeServices(drafts, { _, _ -> emptyList() }),
        backgroundScope,
        request,
        ComposeOrigin("a1", listOf(ComposeAccount("a1", "Work")), emptyList()),
    ).also {
        it.loadIdentities()
        runCurrent()
    }

    @Test
    fun theFilledBccIsNotSavedAloneAndDoesNotEnableSend() =
        runTest {
            val drafts = FakeDrafts(signed = listOf(work, sales))
            val state = state(drafts)
            assertEquals(listOf(archive), state.draft.bcc)
            assertFalse(state.edited)
            assertFalse(state.canSend)
            assertEquals(emptyList(), state.sendsTo)

            state.close()
            runCurrent()
            assertEquals(emptyList(), drafts.saved)
        }

    @Test
    fun anotherFromSwapsItsOwnBccAndARemovedOneStaysAway() =
        runTest {
            val state = state(FakeDrafts(signed = listOf(work, sales)))
            val own = MailSender("", "lee@example.com")
            state.edit { it.copy(bcc = it.bcc + own) }
            assertTrue(state.canSend)

            state.chooseFrom(sales)
            assertEquals(listOf(own, crm), state.draft.bcc)
            state.edit { it.copy(bcc = listOf(own)) }
            state.chooseFrom(sales)
            assertEquals(listOf(own), state.draft.bcc)
        }

    @Test
    fun aResumedDraftKeepsItsOwnBcc() =
        runTest {
            val saved = Draft("a1", from = work.sender, emailId = "d0")
            val resume = ComposeRequest.Resume(saved, ComposeRequest.New())
            val state = state(FakeDrafts(signed = listOf(work, sales)), resume)
            state.chooseFrom(sales)
            assertEquals(emptyList(), state.draft.bcc)
        }
}
