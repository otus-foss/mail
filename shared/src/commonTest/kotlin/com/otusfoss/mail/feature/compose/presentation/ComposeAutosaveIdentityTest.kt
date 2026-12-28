package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.signature
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeAutosaveIdentityTest {
    @Test
    fun changingOnlyTheIdentityOrSignatureSavesAnExistingDraft() =
        runTest {
            val first = SendIdentity("1", MailSender("Me", "me@example.com", "a"), textSignature = "First")
            val second = SendIdentity("2", MailSender("Me", "alias@example.com", "a"), textSignature = "Second")
            val saved = FakeDrafts()
            val drafts =
                object : DraftRepository by saved {
                    override suspend fun identities(accountId: String) = listOf(first, second)
                }
            val state =
                ComposeState(
                    ComposeServices(drafts, { _, _ -> emptyList() }),
                    backgroundScope,
                    ComposeRequest.Resume(
                        Draft(
                            "a",
                            from = first.sender,
                            body = "Hello",
                            emailId = "existing",
                            signature = first.signature,
                        ),
                        ComposeRequest.New(),
                    ),
                    ComposeOrigin("a", listOf(ComposeAccount("a", "A")), emptyList()),
                )
            state.loadIdentities()
            runCurrent()
            state.chooseFrom(second)
            state.close()
            runCurrent()
            assertEquals(second.sender, saved.saved.single().from)
            assertEquals(
                "Second",
                saved.saved
                    .single()
                    .signature.text,
            )

            state.showSignature(false)
            state.close()
            runCurrent()
            assertTrue(
                saved.saved
                    .last()
                    .signature.isEmpty,
            )
            assertEquals(2, saved.saved.size)

            state.close()
            runCurrent()
            assertEquals(2, saved.saved.size)
        }

    @Test
    fun aSaveAskedForDuringAnotherReplacesItsCopyWithTheNewestText() =
        runTest {
            val answer = CompletableDeferred<Unit>()
            val drafts = FakeDrafts(answer = answer)
            val state =
                ComposeState(
                    ComposeServices(drafts, { _, _ -> emptyList() }),
                    backgroundScope,
                    ComposeRequest.New(),
                    ComposeOrigin("a", listOf(ComposeAccount("a", "A")), emptyList()),
                )
            state.edit { it.copy(body = "Hello") }
            advanceTimeBy(3.seconds)
            state.edit { it.copy(body = "Hello!") }
            // As when Mail leaves the screen while the delayed save still waits for the server.
            backgroundScope.launch { state.withSaved() }
            runCurrent()
            assertEquals(1, drafts.saved.size)

            answer.complete(Unit)
            advanceTimeBy(3.seconds)
            assertEquals(listOf(null, "d1"), drafts.saved.map { it.emailId })
            assertEquals("Hello!", drafts.saved.last().body)
        }
}
