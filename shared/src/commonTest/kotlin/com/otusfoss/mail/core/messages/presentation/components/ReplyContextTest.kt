package com.otusfoss.mail.core.messages.presentation.components

import com.otusfoss.core.designsystem.shared.actionbar.components.BarToken
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class ReplyContextTest {
    private val grace = MailSender("Grace Hopper", "grace@example.org")
    private val alan = MailSender("Alan Turing", "alan@example.org")
    private val alias = MailSender("", "ada@ruu.by")
    private val own = OwnAddresses(mapOf("work" to listOf("accounts@ruu.by", "ada@ruu.by")))

    private fun message(
        to: List<MailSender>,
        replyTo: List<MailSender> = emptyList(),
    ) = MailMessage(
        "work/e1",
        grace,
        "Plans",
        "",
        ReceivedAt("2026-10-12", "09:14"),
        MailLocation("Inbox", "Work", "work", "accounts@ruu.by"),
        to = to,
        replyTo = replyTo,
    )

    @Test
    fun replyAllLeavesOutAnAddressThatIsNotTheSignIn() =
        assertEquals("2 people", replyContext(message(listOf(alias, alan)), MailAction.ReplyAll, own)?.subtitle)

    @Test
    fun followUpLeavesOutTheUsersOtherAddresses() =
        assertEquals("Alan Turing", replyContext(message(listOf(alias, alan)), MailAction.FollowUp, own)?.subtitle)

    @Test
    fun aReplyThatGoesElsewhereIsNamedByItsAddressNotTheNameItClaims() {
        val elsewhere = MailSender("Grace from accounts", "billing@example.net")
        val context = replyContext(message(listOf(alias), listOf(elsewhere)), MailAction.Reply, own)

        assertEquals("billing@example.net", context?.subtitle)
        assertEquals("to billing@example.net", context?.description)
        assertEquals(true, context?.keepsEnd)
        assertEquals("B", assertIs<BarToken.Person>(context?.token).avatar.initials)
    }

    @Test
    fun aReplyToSeveralAddressesCountsTheOthers() {
        val replyTo = listOf(grace, MailSender("", "billing@example.net"))
        val context = replyContext(message(listOf(alias), replyTo), MailAction.Reply, own)

        assertEquals("billing@example.net", context?.subtitle)
        assertEquals("to billing@example.net and 1 more", context?.description)
        assertEquals(2, assertIs<BarToken.People>(context?.token).count)
    }

    @Test
    fun replyAllCountsWhomTheDraftGoesTo() {
        val elsewhere = MailSender("Grace Hopper", "billing@example.net")
        val context = replyContext(message(listOf(alias, alan), listOf(elsewhere)), MailAction.ReplyAll, own)

        assertEquals("billing@example.net", context?.subtitle)
        assertEquals("to billing@example.net and 1 more", context?.description)
    }

    @Test
    fun aReplyToTheSendersOwnAddressKeepsTheirName() {
        val own = MailSender("Grace (work)", "GRACE@example.org")

        listOf(emptyList(), listOf(own)).forEach { replyTo ->
            val context = replyContext(message(listOf(alias), replyTo), MailAction.Reply, this.own)
            assertEquals("Grace Hopper", context?.subtitle)
        }
    }
}
