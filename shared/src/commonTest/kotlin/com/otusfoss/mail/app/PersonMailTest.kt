package com.otusfoss.mail.app

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals

/** The mail a person's sheet lists, of the rows the app has loaded. */
class PersonMailTest {
    @Test
    fun theThreeNewestFromThePersonShowNewestFirst() {
        val mails = (1..4).map { day -> from(GRACE, "m$day", day) } + from(ALAN, "other", day = 5)
        assertEquals(listOf("m4", "m3", "m2"), mails.newest())
    }

    @Test
    fun theAddressCountsHoweverItIsWritten() {
        assertEquals(listOf("m1"), listOf(from("Grace@Navy.example ", "m1")).newest())
    }

    @Test
    fun aRowTwoListsShareShowsOnce() {
        assertEquals(listOf("m1"), listOf(from(GRACE, "m1"), from(GRACE, "m1")).newest())
    }

    @Test
    fun draftsAndDiscardedMailStayOut() {
        val draft = from(GRACE, "draft").copy(attributes = MailAttributes(draft = true))
        val spam = from(GRACE, "spam").let { it.copy(location = it.location.copy(mailboxRole = MailboxRole.Junk)) }
        assertEquals(emptyList(), listOf(draft, spam).newest())
    }

    private fun List<MailMessage>.newest() = newestFrom(GRACE).map { it.id }

    private fun from(
        address: String,
        id: String,
        day: Int = 1,
    ) = mailMessage(id, MailSender("", address), received = ReceivedAt("2026-10-0$day", "09:30"))

    private companion object {
        const val GRACE = "grace@navy.example"
        const val ALAN = "alan@bletchley.example"
    }
}
