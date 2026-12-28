package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.Name
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(ExperimentalCoroutinesApi::class)
class ContactsCachedFirstTest {
    @Test
    fun theCachedCardsShowWhileTheServerAnswers() =
        runTest {
            val repository = SlowRepository()
            val state = ContactsState(repository, ContactSync(repository, null, this), this)
            state.loadCards()
            runCurrent()
            assertEquals(listOf("Ada"), state.cards.map { it.displayName })
            repository.answer.complete(snapshot("Ada Lovelace"))
            runCurrent()
            assertEquals(listOf("Ada Lovelace"), state.cards.map { it.displayName })
        }

    @Test
    fun aContactSavedWhileALoadRunsStays() =
        runTest {
            val repository = SlowRepository()
            val state = ContactsState(repository, ContactSync(repository, null, this), this)
            state.loadCards()
            runCurrent()
            state.send(ContactEdit.Create("new", book, Card(name = Name(full = "Ruby Stein"))))
            runCurrent()
            repository.answer.complete(snapshot("Ada"))
            runCurrent()
            assertEquals(listOf("Ada", "Ruby Stein"), state.cards.map { it.displayName })
        }

    @Test
    fun anAccountRemovedDuringALoadLeavesTheList() =
        runTest {
            val repository = SlowRepository()
            val state = ContactsState(repository, ContactSync(repository, null, this), this)
            state.loadCards()
            runCurrent()
            val stale = repository.answer
            repository.answer = CompletableDeferred()
            repository.kept = null
            state.refresh(accountsChanged = true)
            runCurrent()
            assertEquals(emptyList(), state.cards, "The removed account's cards leave at once")
            stale.complete(snapshot("Ada"))
            repository.answer.complete(ContactsSnapshot(emptyList(), emptyList(), hasContacts = true))
            runCurrent()
            assertEquals(emptyList(), state.cards)
        }

    private class SlowRepository : StubContacts() {
        var answer = CompletableDeferred<ContactsSnapshot>()
        var kept: ContactsSnapshot? = snapshot("Ada")

        override suspend fun load() = answer.await()

        override suspend fun cached() = kept
    }

    private companion object {
        val book = BookKey("ada", "a", "b")

        fun snapshot(name: String) =
            ContactsSnapshot(
                books = emptyList(),
                cards = listOf(ContactCard(CardKey("ada", "a", "c1"), Card(name = Name(full = name)), listOf(book))),
                hasContacts = true,
            )
    }
}
