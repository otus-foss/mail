package com.otusfoss.mail.core.messages.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class RecipientTextTest {
    @Test
    fun readsAddressesAndNamedAddressesSeparatedByCommasOrSemicolons() {
        val expected =
            listOf(
                MailSender("", "a@example.com"),
                MailSender("Bob", "b@example.com"),
                MailSender("", "c@example.com"),
            )
        assertEquals(expected, parseRecipients(" a@example.com, Bob <b@example.com>; c@example.com, "))
    }

    @Test
    fun aPastedListWithOnlySpacesOrLineBreaksReadsAsSeveralPeople() {
        val pasted = listOf("ada@example.com bob@example.com", "ada@example.com\nbob@example.com")
        val expected = listOf(MailSender("", "ada@example.com"), MailSender("", "bob@example.com"))
        pasted.forEach { assertEquals(expected, parseRecipients(it), it) }

        val named = listOf(MailSender("Ada", "ada@example.com"), MailSender("Bob Ray", "bob@example.com"))
        assertEquals(named, parseRecipients("Ada <ada@example.com> Bob Ray <bob@example.com>"))
        assertEquals(named, parseRecipients("Ada ada@example.com Bob Ray bob@example.com"))
    }

    @Test
    fun aBareAddressBeforeANamedOneIsItsOwnPerson() {
        val bob = MailSender("Bob", "bob@example.com")
        val ada = MailSender("", "ada@example.com")
        assertEquals(listOf(ada, bob), parseRecipients("ada@example.com Bob <bob@example.com>"))
        assertEquals(listOf(ada, bob), parseRecipients("ada@example.com \"Bob\" <bob@example.com>"))
        assertEquals(
            listOf(ada, MailSender("", "cy@example.com"), bob),
            parseRecipients("ada@example.com cy@example.com Bob <bob@example.com>"),
        )
        assertEquals(listOf(ada, bob.copy(name = "")), parseRecipients("ada@example.com <bob@example.com>"))
    }

    @Test
    fun anAddressCanBeTheNameWhenItIsQuotedOrTheSame() {
        val itself = listOf(MailSender("bob@example.com", "bob@example.com"))
        assertEquals(itself, parseRecipients("bob@example.com <bob@example.com>"))
        val named = listOf(MailSender("ada@example.com for Bob", "bob@example.com"))
        assertEquals(named, parseRecipients("\"ada@example.com for Bob\" <bob@example.com>"))
        assertEquals(named, parseRecipients(named.recipientText()))
    }

    @Test
    fun wordsWithoutAnAddressStayTogether() {
        assertEquals(listOf(MailSender("", "grace hop")), parseRecipients("grace hop"))
        assertEquals(
            listOf(MailSender("", "ada@example.com"), MailSender("", "grace hop")),
            parseRecipients("ada@example.com grace hop"),
        )
    }

    @Test
    fun anAddressHasOneAtWithSomethingOnBothSides() {
        assertTrue(isAddress("ada@example.com"))
        listOf("ada", "ada@", "@example.com", "ada@bob@example.com").forEach { assertFalse(isAddress(it), it) }
    }

    @Test
    fun quotedNamesMayHoldSeparators() {
        assertEquals(listOf(MailSender("Doe, Jo", "jo@example.com")), parseRecipients("\"Doe, Jo\" <jo@example.com>"))
    }

    @Test
    fun anUnfinishedOrEmptyFieldReadsAsNoOne() {
        assertEquals(emptyList(), parseRecipients(" , ;"))
        assertEquals(emptyList(), parseRecipients("Bob <>"))
    }

    @Test
    fun writtenTextReadsBackAsTheSamePeople() {
        val people =
            listOf(
                MailSender("Doe, Jo", "jo@example.com"),
                MailSender("", "a@example.com"),
                MailSender("Ada", "ada@example.com"),
            )
        assertEquals("\"Doe, Jo\" <jo@example.com>, a@example.com, Ada <ada@example.com>", people.recipientText())
        assertEquals(people, parseRecipients(people.recipientText()))
    }
}
