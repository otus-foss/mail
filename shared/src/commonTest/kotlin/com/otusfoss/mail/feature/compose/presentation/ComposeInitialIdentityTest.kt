package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OriginalMessage
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeInitialIdentityTest {
    private val work = SendIdentity("1", MailSender("Work", "work@example.com", "work"))
    private val home = SendIdentity("1", MailSender("Home", "home@example.com", "home"))

    @Test
    fun recentIdentitySelectsItsAccountBeforeSaving() =
        runTest {
            val saved = FakeDrafts()
            val state = state(saved)

            state.loadIdentities()
            runCurrent()
            assertEquals(home.sender, state.draft.from)
            assertEquals("home", state.draft.accountId)
            state.edit { it.copy(body = "Hello") }
            state.close()
            runCurrent()
            assertEquals("home", saved.saved.single().accountId)
        }

    @Test
    fun typingBeforeIdentitiesLoadMovesTheEarlyCopyToTheChosenAccount() =
        runTest {
            val answer = CompletableDeferred<Unit>()
            val loaded = CompletableDeferred<Unit>()
            val saved = FakeDrafts(answer = answer)
            val state = state(saved, loaded)

            state.loadIdentities()
            state.edit { it.copy(body = "Hello") }
            advanceTimeBy(DELAY + 1)
            loaded.complete(Unit)
            runCurrent()
            assertEquals("home", state.draft.accountId)
            answer.complete(Unit)
            runCurrent()
            state.close()
            runCurrent()
            assertEquals(listOf("work", "home"), saved.saved.map { it.accountId })
            assertEquals(listOf("d1"), saved.discarded)
            assertEquals("d2", state.draft.emailId)
        }

    @Test
    fun keptIdentitiesShowBeforeTheServerAnswersAndAChoiceStays() =
        runTest {
            val loaded = CompletableDeferred<Unit>()
            val state =
                state(FakeDrafts(), loaded, kept = listOf(work, home.copy(sender = home.sender.copy(name = "Old"))))

            state.loadIdentities()
            runCurrent()
            assertEquals("Old", state.draft.from?.name)
            state.chooseFrom(work)
            loaded.complete(Unit)
            runCurrent()
            assertEquals(work.sender, state.draft.from)
            assertEquals(listOf(work, home), state.identities)
        }

    @Test
    fun aKeptIdentityTheServerRenamedTakesItsNewName() =
        runTest {
            val loaded = CompletableDeferred<Unit>()
            val state =
                state(FakeDrafts(), loaded, kept = listOf(work, home.copy(sender = home.sender.copy(name = "Old"))))

            state.loadIdentities()
            runCurrent()
            loaded.complete(Unit)
            runCurrent()
            assertEquals(home.sender, state.draft.from)
        }

    /** The server gives its identities new ids after some changes, such as a new signature. */
    @Test
    fun aChosenAddressStaysWhenTheServerGaveItAnotherId() =
        runTest {
            val loaded = CompletableDeferred<Unit>()
            val state = state(FakeDrafts(), loaded, kept = listOf(work.copy(id = "old"), home))

            state.loadIdentities()
            runCurrent()
            state.chooseFrom(state.identities.first())
            loaded.complete(Unit)
            runCurrent()
            assertEquals(work.sender, state.draft.from)
            assertEquals("work", state.draft.accountId)
        }

    @Test
    fun aChosenAddressThatIsGoneGivesWayToOneOfItsOwnAccount() =
        runTest {
            val loaded = CompletableDeferred<Unit>()
            val former = SendIdentity("2", MailSender("Former", "former@example.com", "work"))
            val state = state(FakeDrafts(), loaded, kept = listOf(work, former, home))

            state.loadIdentities()
            runCurrent()
            state.chooseFrom(former)
            loaded.complete(Unit)
            runCurrent()
            assertEquals(work.sender, state.draft.from)
        }

    /** Closing saves the draft, and an answer that comes later must not save it again elsewhere. */
    @Test
    fun identitiesThatArriveAfterClosingChangeNothing() =
        runTest {
            val loaded = CompletableDeferred<Unit>()
            val saved = FakeDrafts()
            val former = SendIdentity("9", MailSender("Former", "former@example.com", "home"))
            val state = state(saved, loaded, kept = listOf(work, former))

            state.loadIdentities()
            runCurrent()
            val from = state.draft.from
            state.edit { it.copy(body = "Hello") }
            state.close()
            runCurrent()
            loaded.complete(Unit)
            advanceTimeBy(DELAY + 1)
            assertEquals(from, state.draft.from)
            assertEquals(1, saved.saved.size)
        }

    @Test
    fun aReplyToAllDropsAnAliasThatOnlyTheIdentitiesName() =
        runTest {
            val alias = MailSender("Work", "alias@example.com", "work")
            val original =
                OriginalMessage(
                    accountId = "work",
                    emailId = "m1",
                    subject = "Lunch",
                    from = MailSender("Lee", "lee@example.com", "work"),
                    to = listOf(alias, work.sender),
                    cc = emptyList(),
                    sentLabel = "2026-10-11 12:30",
                    body = "",
                )
            val state =
                state(
                    FakeDrafts(),
                    request = ComposeRequest.Reply(original, all = true),
                    served = listOf(work, SendIdentity("2", alias), home),
                )

            state.loadIdentities()
            runCurrent()

            assertEquals(listOf("lee@example.com"), state.draft.to.map { it.address })
            assertEquals(emptyList(), state.draft.cc)
        }

    @Test
    fun aFirstAnswerAfterClosingKeepsTheDraftInItsAccount() =
        runTest {
            val loaded = CompletableDeferred<Unit>()
            val saved = FakeDrafts()
            // Work has no address to send from, so only Home's come.
            val state = state(saved, loaded, served = listOf(home))

            state.loadIdentities()
            runCurrent()
            state.edit { it.copy(body = "Hello") }
            state.close()
            runCurrent()
            loaded.complete(Unit)
            advanceTimeBy(DELAY + 1)
            assertEquals("work", state.draft.accountId)
            assertEquals(listOf("work"), saved.saved.map { it.accountId })
        }

    @Test
    fun aReplyWaitsWhenItsAccountCannotBeAskedForAddresses() =
        runTest {
            val original =
                OriginalMessage(
                    "work",
                    "m1",
                    "Lunch",
                    MailSender("Lee", "lee@example.com"),
                    listOf(work.sender),
                    emptyList(),
                    sentLabel = "2026-10-11 12:30",
                    body = "",
                )
            val state =
                state(
                    FakeDrafts(),
                    request = ComposeRequest.Reply(original, false),
                    served = listOf(home),
                    down = { "work" },
                )

            state.loadIdentities()
            runCurrent()

            assertNull(state.draft.from)
            assertEquals("work", state.draft.accountId)
        }

    @Test
    fun anAccountThatCouldNotBeAskedIsSaidAndRetryAsksItAgain() =
        runTest {
            var down: String? = "work"
            val served = mutableListOf(home)
            val original =
                OriginalMessage(
                    "work",
                    "m1",
                    "Lunch",
                    home.sender,
                    listOf(work.sender),
                    emptyList(),
                    "2026-10-11 12:30",
                    "",
                )
            val reply = ComposeRequest.Reply(original, false)
            val state = state(FakeDrafts(), request = reply, served = served, down = { down })

            state.loadIdentities()
            runCurrent()
            assertTrue(state.addressesMissing)

            down = null
            served += work
            state.loadIdentities(again = true)
            assertFalse(state.addressesMissing)
            runCurrent()
            assertEquals(work.sender, state.draft.from)
            assertFalse(state.addressesMissing)
        }

    private fun TestScope.state(
        saved: FakeDrafts,
        loaded: CompletableDeferred<Unit> = CompletableDeferred(Unit),
        kept: List<SendIdentity> = emptyList(),
        request: ComposeRequest = ComposeRequest.New(),
        served: List<SendIdentity> = listOf(work, home),
        down: () -> String? = { null },
    ): ComposeState {
        val drafts =
            object : DraftRepository by saved {
                override fun identitiesMissing(accountId: String) = accountId == down()

                override suspend fun keptIdentities(accountId: String) = kept.filter { it.accountId == accountId }

                override suspend fun identities(accountId: String): List<SendIdentity> {
                    loaded.await()
                    return served.filter { it.accountId == accountId }
                }
            }
        return ComposeState(
            ComposeServices(drafts, { _, _ -> emptyList() }),
            backgroundScope,
            request,
            ComposeOrigin(
                "work",
                listOf(ComposeAccount("work", "Work"), ComposeAccount("home", "Home")),
                listOf(work.sender.address, home.sender.address),
                recentFrom = listOf(home.sender.address),
            ),
            saveDelayMillis = DELAY,
        )
    }

    private companion object {
        const val DELAY = 1_000L
    }
}
