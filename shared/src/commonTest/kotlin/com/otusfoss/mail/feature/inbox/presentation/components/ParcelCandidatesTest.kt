package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

class ParcelCandidatesTest {
    private val asked = mutableListOf<String>()
    private val parcels =
        ParcelCandidates {
            asked += it.id
            "parcel" in it.subject
        }
    private val list = List(100) { row(it, if (it % 10 == 0) "Your parcel $it" else "Notes $it") }

    private fun row(
        number: Int,
        subject: String,
    ) = MailMessage(
        id = "a/$number",
        sender = MailSender("Ruby Stein", "ruby@example.org"),
        subject = subject,
        body = "",
        received = ReceivedAt("2026-12-10", "09:30"),
        location = MailLocation("Inbox", "Ruby", "a"),
    )

    private fun askedAbout(messages: List<MailMessage>): List<String> {
        asked.clear()
        assertEquals(messages.filter { "parcel" in it.subject }, parcels.among(messages))
        return asked.toList()
    }

    @Test
    fun asksAboutEveryRowOnce() {
        assertEquals(list.map { it.id }, askedAbout(list))
        assertEquals(emptyList(), askedAbout(list))
    }

    @Test
    fun asksOnlyAboutRowsThatChangedOrArrived() {
        askedAbout(list)
        val edited = list.map { if (it.id == "a/3") it.copy(subject = "Your parcel is here") else it }
        assertEquals(listOf("a/3"), askedAbout(edited))
        val draft = edited.map { if (it.id == "a/10") it.copy(attributes = MailAttributes(draft = true)) else it }
        assertEquals(listOf("a/10"), askedAbout(draft))
        val page = List(50) { row(100 + it, "Your parcel ${100 + it}") }
        assertEquals(page.map { it.id }, askedAbout(draft + page))
    }

    @Test
    fun followsTheListWithoutAskingAgain() {
        askedAbout(list)
        assertEquals(emptyList(), askedAbout(list.reversed()))
        assertEquals(emptyList(), askedAbout(list.drop(5)))
    }

    @Test
    fun answersWithTheNewestCopyOfARow() {
        askedAbout(list)
        val copies = list.map { it.copy() }
        assertEquals(emptyList(), askedAbout(copies))
        parcels.among(copies).forEachIndexed { at, found -> assertSame(copies[at * 10], found) }
    }

    @Test
    fun forgetsRowsThatLeaveTheList() {
        askedAbout(list)
        askedAbout(list.take(1))
        assertEquals(list.drop(1).map { it.id }, askedAbout(list))
    }
}
