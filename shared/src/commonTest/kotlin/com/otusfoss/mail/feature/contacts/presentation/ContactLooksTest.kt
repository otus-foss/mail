package com.otusfoss.mail.feature.contacts.presentation

import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import kotlin.test.Test
import kotlin.test.assertEquals

class ContactLooksTest {
    @Test
    fun aBookWhoseNameAnotherHasSaysWhoseItIs() {
        val books =
            listOf(
                ContactBook(BookKey("work", "a", "b"), "Contacts", loginName = "Work"),
                ContactBook(BookKey("home", "a", "b"), "Contacts", loginName = "Home"),
                ContactBook(BookKey("home", "a", "c"), "Team", loginName = "Home"),
            )
        assertEquals(listOf("Contacts · Work", "Contacts · Home", "Team"), books.map { it.title(books) })
    }
}
