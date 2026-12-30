package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.EmailAddress
import com.otusfoss.core.jscontact.Name
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ContactPeopleTest {
    private val card =
        ContactCard(
            CardKey("ada", "a", "c1"),
            Card(name = Name(full = "Ada Lovelace"), emails = mapOf("e" to EmailAddress("Countess@Example.org"))),
            emptyList(),
        )

    @Test
    fun aSearchNeedsEveryWordInANameOrAnAddressWithoutCase() {
        val person = ContactPerson(listOf(card))
        assertTrue(person.matches(" LOVE countess@example "))
        assertFalse(person.matches("love grace"))
    }
}
