package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.CardKind
import com.otusfoss.core.jscontact.EmailAddress
import com.otusfoss.core.jscontact.Name
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAnswer
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.ContactCard
import com.otusfoss.mail.feature.contacts.domain.ContactEdit
import com.otusfoss.mail.feature.contacts.domain.ContactWriteException
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.feature.contacts.domain.ContactsSnapshot
import com.otusfoss.mail.feature.contacts.domain.MergePlan
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ContactGroupsTest {
    private val personal = BookKey("ada", "a", "personal")
    private val work = BookKey("ada", "a", "work")
    private val bobs = BookKey("bob", "m", "personal")

    private val first = card(personal, "c1", "uid-1", "ruby@studio.test")
    private val second = card(personal, "c2", "uid-2", "ruby@home.test")
    private val family = group(personal, "g", "uid-2")

    @Test
    fun mergingKeepsThePersonInTheirGroup() =
        runTest {
            val repository = Repository(first, second, family)
            val state = loaded(repository)
            state.merge(MergePlan(listOf(first, second), first.key, emptySet(), personal, deleteOthers = true))
            runCurrent()
            assertEquals(setOf("uid-1"), repository.memberUpdates.single())
            assertEquals(listOf(second.key), repository.deletes)
        }

    @Test
    fun aRefusedGroupChangeKeepsTheCardTheMergeWouldRemove() =
        runTest {
            val repository = Repository(first, second, family, refuseGroups = true)
            val state = loaded(repository)
            state.merge(MergePlan(listOf(first, second), first.key, emptySet(), personal, deleteOthers = true))
            runCurrent()
            assertTrue(repository.deletes.isEmpty())
            assertTrue(state.cards.any { it.key == second.key })
        }

    @Test
    fun deletingAMergedCardDropsWhatWaitedForIt() =
        runTest {
            val repository = Repository(first, second, family, offline = true)
            val state = loaded(repository)
            val merged = state.merge(MergePlan(listOf(first, second), first.key, emptySet(), work, deleteOthers = true))
            runCurrent()
            state.delete(listOf(merged))
            // The server may hold the new card after a lost answer, so its own delete still goes there.
            assertEquals(
                setOf(merged),
                state.sync.edits
                    .map { it.key }
                    .toSet(),
            )
        }

    @Test
    fun aCardMergedIntoAnotherBookGetsItsOwnUid() =
        runTest {
            val state = loaded(Repository(first, second, offline = true))
            state.merge(MergePlan(listOf(first, second), first.key, emptySet(), work))
            val created =
                state.sync.edits
                    .filterIsInstance<ContactEdit.Create>()
                    .single()
            assertNotEquals("uid-1", created.card.uid)
        }

    @Test
    fun aGroupNamesTheCardOfItsOwnAccount() =
        runTest {
            val elsewhere = card(bobs, "c9", "uid-2", "ruby@elsewhere.test")
            val state = loaded(Repository(second, elsewhere, family))
            assertEquals(listOf(second.key), state.members(family).flatMap { it.cards }.map { it.key })
            assertEquals(emptyList(), state.groupsOf(elsewhere))
        }

    private fun TestScope.loaded(repository: Repository): ContactsState {
        val state = ContactsState(repository, sync(repository), this)
        state.loadCards()
        runCurrent()
        return state
    }

    private fun card(
        book: BookKey,
        id: String,
        uid: String,
        address: String,
    ) = ContactCard(
        CardKey(book.loginId, book.accountId, id),
        Card(
            id = id,
            uid = uid,
            name = Name(full = address),
            emails = mapOf("e" to EmailAddress(address)),
            addressBookIds = mapOf(book.bookId to true),
        ),
        listOf(book),
    )

    private fun group(
        book: BookKey,
        id: String,
        member: String,
    ) = ContactCard(
        CardKey(book.loginId, book.accountId, id),
        Card(id = id, kind = CardKind.Group, uid = "uid-$id", members = mapOf(member to true)),
        listOf(book),
    )

    private inner class Repository(
        private vararg val cards: ContactCard,
        private val refuseGroups: Boolean = false,
        private val offline: Boolean = false,
    ) : StubContacts() {
        val memberUpdates = mutableListOf<Set<String>>()
        val deletes = mutableListOf<CardKey>()

        override suspend fun load() =
            ContactsSnapshot(
                books = listOf(personal, work, bobs).map { ContactBook(it, it.bookId, "Ada") },
                cards = cards.toList(),
                hasContacts = true,
            )

        override suspend fun create(
            book: BookKey,
            card: Card,
        ): CardKey {
            if (offline) throw ContactWriteException(ContactWriteFailure.Offline)
            return CardKey(book.loginId, book.accountId, "server")
        }

        override suspend fun update(
            key: CardKey,
            before: Card,
            after: Card,
        ) {
            if (offline) throw ContactWriteException(ContactWriteFailure.Offline)
            if (after.kind != CardKind.Group) return
            if (refuseGroups) throw ContactWriteException(ContactWriteFailure.ReadOnly, JmapException.Unauthorized())
            memberUpdates += after.members.orEmpty().keys
        }

        override suspend fun delete(keys: List<CardKey>): List<ContactAnswer> {
            deletes += keys
            return super.delete(keys)
        }
    }
}
