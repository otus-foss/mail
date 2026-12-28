package com.otusfoss.mail.feature.contacts.domain

import com.otusfoss.core.jscontact.Address
import com.otusfoss.core.jscontact.Anniversary
import com.otusfoss.core.jscontact.AnniversaryKind
import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.ContactContext
import com.otusfoss.core.jscontact.EmailAddress
import com.otusfoss.core.jscontact.Name
import com.otusfoss.core.jscontact.NameComponent
import com.otusfoss.core.jscontact.NameComponentKind
import com.otusfoss.core.jscontact.OrgUnit
import com.otusfoss.core.jscontact.Organization
import com.otusfoss.core.jscontact.PartialDate
import com.otusfoss.core.jscontact.Phone
import com.otusfoss.core.jscontact.Timestamp
import com.otusfoss.core.jscontact.Title
import com.otusfoss.core.jscontact.TitleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class ContactDraftTest {
    private val key = CardKey("ada", "a", "c1")

    @Test
    fun aNewAddressNeverReplacesOneTheCardKeeps() {
        val card = Card(emails = mapOf("e1n" to EmailAddress("a@example.org"), "e2n" to EmailAddress("b@example.org")))
        val draft =
            ContactDraft(emails = listOf(DraftValue("e2n", "b@example.org"), DraftValue(value = "c@example.org")))
        val saved =
            draft
                .applyTo(card)
                .emails
                .orEmpty()
                .values
                .map { it.address }
        assertEquals(listOf("b@example.org", "c@example.org"), saved)
    }

    @Test
    fun savingKeepsWhatTheEditorDoesNotShow() {
        val card =
            Card(
                organizations = mapOf("o" to Organization("Analytical Engines", units = listOf(OrgUnit("Research")))),
                titles = mapOf("t" to Title("Lead", kind = TitleKind.Role)),
            )
        val saved = ContactDraft.of(ContactCard(key, card, emptyList())).copy(title = "Head").applyTo(card)
        assertEquals(listOf(OrgUnit("Research")), saved.organizations?.get("o")?.units)
        assertEquals(Title("Head", kind = TitleKind.Role), saved.titles?.get("t"))
    }

    @Test
    fun addingAnAddressKeepsTheNameAsTheCardHasIt() {
        val name =
            Name(
                components =
                    listOf(
                        NameComponent("Dr.", NameComponentKind.Title),
                        NameComponent("Ada", NameComponentKind.Given),
                        NameComponent("King", NameComponentKind.Surname),
                    ),
                isOrdered = true,
                defaultSeparator = " ",
                full = "Dr. Ada King, Countess of Lovelace",
            )
        assertEquals(name, withNewAddress(Card(name = name)).name)
    }

    @Test
    fun addingAnAddressKeepsANameWithOnlyItsFullForm() {
        val name = Name(full = "Ada Lovelace")
        assertEquals(name, withNewAddress(Card(name = name)).name)
    }

    @Test
    fun editingTheNameRebuildsIt() {
        val card = Card(name = Name(full = "Ada Lovelace"))
        val draft = ContactDraft.of(ContactCard(key, card, emptyList()))
        val saved = draft.copy(given = "Ada", surname = "King").applyTo(card)
        assertEquals("Ada King", saved.name?.full)
    }

    @Test
    fun editingTheNoteKeepsWhatTheEditorCannotShow() {
        val born = Anniversary(AnniversaryKind.Birth, Timestamp(Instant.parse("1815-12-10T13:00:00Z")))
        val both = mapOf(ContactContext.Work to true, ContactContext.Private to true)
        val card =
            Card(
                emails =
                    mapOf(
                        "a" to EmailAddress("a@example.org", contexts = both, pref = 2),
                        "b" to EmailAddress("b@example.org"),
                    ),
                phones = mapOf("p" to Phone("+41 44 555 01 99", contexts = both)),
                anniversaries = mapOf("k8" to born),
                organizations = mapOf("o" to Organization(units = listOf(OrgUnit("Research")))),
            )
        val saved = ContactDraft.of(ContactCard(key, card, emptyList())).copy(note = "Met in Zurich").applyTo(card)
        assertEquals(card.copy(name = saved.name, notes = saved.notes), saved)
    }

    @Test
    fun aNewBirthdayKeepsThePlaceOfBirth() {
        val born = Anniversary(AnniversaryKind.Birth, PartialDate(month = 12, day = 10), Address(full = "London"))
        val card = Card(anniversaries = mapOf("k8" to born))
        val day = PartialDate(month = 12, day = 11)
        val saved = ContactDraft.of(ContactCard(key, card, emptyList())).copy(birthday = day).applyTo(card)
        assertEquals(mapOf("k8" to born.copy(date = day)), saved.anniversaries)
    }

    @Test
    fun anAddedAddressDoesNotTakeThePlaceOfTheOneMailFillsIn() {
        val card = Card(emails = mapOf("x" to EmailAddress("first@example.org")))
        val saved = ContactCard(key, withNewAddress(card), emptyList())
        assertEquals("first@example.org", saved.emails.first().value)
    }

    @Test
    fun correctingTheGivenNameKeepsTheSecondSurname() {
        val name =
            Name(
                components =
                    listOf(
                        NameComponent("Gabrel", NameComponentKind.Given),
                        NameComponent("García", NameComponentKind.Surname),
                        NameComponent("Márquez", NameComponentKind.Surname2),
                    ),
                full = "Gabrel García Márquez",
            )
        val card = Card(name = name)
        val saved = ContactDraft.of(ContactCard(key, card, emptyList())).copy(given = "Gabriel").applyTo(card)
        assertEquals("Gabriel García Márquez", saved.name?.full)
    }

    private fun withNewAddress(card: Card): Card {
        val draft = ContactDraft.of(ContactCard(key, card, emptyList()))
        return draft.copy(emails = draft.emails + DraftValue(value = "ada@example.org")).applyTo(card)
    }
}
