package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.Name
import kotlin.test.Test
import kotlin.test.assertEquals

class ContactQueueTest {
    private val book = BookKey("ada", "a", "b")

    @Test
    fun aCardWhoseDeleteWaitsForARefusedMergeStillShows() {
        val card = ContactCard(CardKey("ada", "a", "c1"), Card(name = Name(full = "Ada")), listOf(book))
        val merge = ContactEdit.Create("m", book, Card(name = Name(full = "Ada Lovelace")))
        val edits = listOf(merge, ContactEdit.Delete("d", card.key, waitsFor = merge.id))
        val shown = applyEdits(listOf(card), edits, mapOf(merge.id to ContactWriteFailure.ReadOnly))
        assertEquals(listOf(card.key, merge.key), shown.map { it.key })
    }

    @Test
    fun aRefusedChangeOfACardDeletedElsewhereStillShows() {
        val before = Card(id = "c1", name = Name(full = "Ada"), addressBookIds = mapOf("b" to true))
        val edit =
            ContactEdit.Update("u", CardKey("ada", "a", "c1"), before, before.copy(name = Name(full = "Ada King")))
        val shown = applyEdits(emptyList(), listOf(edit), mapOf(edit.id to ContactWriteFailure.Refused))
        assertEquals(listOf("Ada King" to listOf(book)), shown.map { it.displayName to it.books })
    }

    @Test
    fun aNewCardALoadAlreadyHoldsIsNotAddedTwice() {
        val create = ContactEdit.Create("n", book, Card(name = Name(full = "Ada")))
        val made = CardKey("ada", "a", "made")
        val loaded = ContactCard(made, create.card, listOf(book))
        assertEquals(listOf(made), afterSent(listOf(loaded), listOf(create), mapOf(create.key to made)).map { it.key })
    }

    @Test
    fun deletingAnUnsentMergedCardKeepsTheCardsItWasToReplace() {
        val merge = ContactEdit.Create("m", book, Card(name = Name(full = "Ada")))
        val waiting = ContactEdit.Delete("d", CardKey("ada", "a", "c1"), waitsFor = merge.id)
        assertEquals(emptyList(), enqueueAll(listOf(merge, waiting), listOf(ContactEdit.Delete("x", merge.key))))
    }

    @Test
    fun deletingAMergedCardOnItsWayDeletesOnlyThatCard() {
        val merge = ContactEdit.Create("m", book, Card(name = Name(full = "Ada")))
        val waiting = ContactEdit.Delete("d", CardKey("ada", "a", "c1"), waitsFor = merge.id)
        val delete = ContactEdit.Delete("x", merge.key)
        assertEquals(listOf(merge, delete), enqueueAll(listOf(merge, waiting), listOf(delete), sending = setOf("m")))
    }

    @Test
    fun removingAnAccountDropsTheDeletesWaitingForItsChanges() {
        val merge = ContactEdit.Create("m", BookKey("work", "a", "b"), Card(name = Name(full = "Ada")))
        val delete = ContactEdit.Delete("d", CardKey("home", "a", "c1"), waitsFor = merge.id)
        val other = ContactEdit.Delete("e", CardKey("home", "a", "c2"))
        val saved = mapOf(ContactStore.EDITS.entry(listOf(merge, delete, other)))
        assertEquals(listOf(other), ContactStore.EDITS.of(ContactStore.forget(saved, "work")))
    }
}
