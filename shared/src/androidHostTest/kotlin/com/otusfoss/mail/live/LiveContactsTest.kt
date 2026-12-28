package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.mail.feature.contacts.domain.ContactDraft
import com.otusfoss.mail.feature.contacts.domain.DraftValue
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveContactsTest {
    @Test
    fun addsChangesAndDeletesAContact() =
        live { server ->
            val session = OtherClient(server, server.user).connection.session()
            assumeTrue("${server.name} has no contacts", session.accountFor(JmapCapability.CONTACTS) != null)
            val mail = LiveMail.signedIn(server)
            val contacts = mail.services.contacts

            val before = contacts.load()
            assertTrue(before.hasContacts)
            assertEquals(emptyList(), before.failedLogins)
            val books = before.books.filter { it.key.loginId == mail.loginId && it.canWrite }
            val book = assertNotNull(books.firstOrNull { it.isDefault } ?: books.firstOrNull(), "No address book")

            val address = "${unique("hedy")}@example.org"
            val draft = ContactDraft(given = "Hedy", surname = "Lamarr", emails = listOf(DraftValue(value = address)))
            val card = draft.applyTo()
            val key = assertNotNull(contacts.create(book.key, listOf(card)).single().created)
            val created = assertNotNull(contacts.load().cards.firstOrNull { it.key == key })
            assertEquals(
                listOf(address),
                created.card.emails
                    .orEmpty()
                    .values
                    .map { it.address },
            )

            val renamed = draft.copy(surname = "Markey").applyTo(created.card)
            contacts.update(key, created.card, renamed)
            val changed = assertNotNull(contacts.load().cards.firstOrNull { it.key == key })
            assertTrue(
                changed.card.name
                    ?.components
                    .orEmpty()
                    .any { it.value == "Markey" },
                "The name is ${changed.card.name}",
            )

            contacts.delete(listOf(key))
            assertNull(contacts.load().cards.firstOrNull { it.key == key })
        }
}
