package com.otusfoss.mail.feature.contacts.presentation.components

import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.presentation.ContactSync
import com.otusfoss.mail.feature.contacts.presentation.ContactsState
import com.otusfoss.mail.feature.contacts.presentation.StubContacts
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsEmptyTest {
    @Test
    fun aFailedLoadSaysSoAndARetryShowsItIsLoading() =
        runTest {
            val server = Answers()
            val state = server.state(backgroundScope)
            state.loadCards()
            runCurrent()
            assertEquals(ContactsEmptyKind.Loading, state.kind())

            server.answers(snapshot(failed = listOf("ada")))
            runCurrent()
            assertEquals(ContactsEmptyKind.Failed, state.kind())

            state.loadCards()
            runCurrent()
            assertEquals(ContactsEmptyKind.Loading, state.kind())
        }

    @Test
    fun anAnswerSaysWhatIsMissing() =
        runTest {
            val server = Answers()
            val state = server.state(backgroundScope)
            state.loadCards()
            runCurrent()
            server.answers(snapshot())
            runCurrent()
            assertEquals(ContactsEmptyKind.Empty, state.kind())
            assertEquals(ContactsEmptyKind.NoMatches, state.kind(searching = true))
            assertEquals(null, emptyKind(state, nothingShown = false, searching = false))

            state.loadCards()
            runCurrent()
            server.answers(snapshot(hasContacts = false))
            runCurrent()
            assertEquals(ContactsEmptyKind.NoContacts, state.kind(searching = true))
        }

    /** A server whose next answer waits until [answers] gives it. */
    private class Answers : StubContacts() {
        private var next = CompletableDeferred<ContactsSnapshot>()

        fun state(scope: CoroutineScope) = ContactsState(this, ContactSync(this, null, scope), scope)

        fun answers(snapshot: ContactsSnapshot) {
            val waiting = next
            next = CompletableDeferred()
            waiting.complete(snapshot)
        }

        override suspend fun load() = next.await()

        override suspend fun cached() = null
    }

    private companion object {
        fun ContactsState.kind(searching: Boolean = false) = emptyKind(this, nothingShown = true, searching = searching)

        fun snapshot(
            hasContacts: Boolean = true,
            failed: List<String> = emptyList(),
        ) = ContactsSnapshot(emptyList(), emptyList(), hasContacts, failedLogins = failed)
    }
}
