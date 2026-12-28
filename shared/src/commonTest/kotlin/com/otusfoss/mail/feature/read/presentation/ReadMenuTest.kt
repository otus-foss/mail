package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.Delivery
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which sections the ⋯ menu has and what it leaves out, by page. */
class ReadMenuTest {
    private val me = MailSender("Ada", "me@example.org")
    private val grace = MailSender("Grace Hopper", "grace@example.org")
    private val own = OwnAddresses(mapOf("ada" to listOf(me.address)))

    private fun message(sender: MailSender = grace) =
        MailMessage(
            id = "ada/e1",
            sender = sender,
            subject = "Q4 launch plan",
            body = "",
            received = ReceivedAt("2026-10-12", "09:14"),
            location = MailLocation("Inbox", "Ada", "ada"),
            to = listOf(me),
        )

    private fun ReadMenu.parts() = sections.map { it.part }

    private fun ReadMenu.first() = sections.first().entries

    @Test
    fun onlyAnOlderThreadPageOffersDeletingThisMessage() {
        assertEquals(
            ReadMenuEntry.DeleteThisMessage,
            readMenu(ReadPage(message(), own, index = 4, count = 6)).first().last(),
        )
        assertFalse(ReadMenuEntry.DeleteThisMessage in readMenu(ReadPage(message(), own, index = 0, count = 6)).first())
    }

    @Test
    fun aPageThatWaitsToBeSentOffersNoDeleteOfItsOwn() {
        val scheduled = MailLocation("Scheduled", "Ada", "ada", mailboxRole = MailboxRole.Scheduled)
        val menu = readMenu(ReadPage(message(me).copy(location = scheduled), own, index = 1, count = 2))
        assertFalse(ReadMenuEntry.DeleteThisMessage in menu.first())
    }

    @Test
    fun aThreadMovesAndMutesFromItsConversationSection() {
        val menu = readMenu(ReadPage(message(), own, count = 6, muted = true))
        assertEquals(
            listOf(ReadMenuPart.ThisMessage, ReadMenuPart.Sender("Grace Hopper"), ReadMenuPart.Conversation),
            menu.parts(),
        )
        assertTrue(ReadMenuEntry.Mute(on = true) in menu.sections.last().entries)
        assertTrue(menu.first().none { it is ReadMenuEntry.Act && it.action == MailAction.Move })
    }

    @Test
    fun entriesForMailsActionsKeepThemOutOfTheBarsLeftovers() {
        val thread = readMenu(ReadPage(message(), own, count = 6)).covers
        assertTrue(MailAction.BlockSender in thread && MailAction.Mute in thread)
        assertFalse(MailAction.Mute in readMenu(ReadPage(message(), own)).covers, "A single message has no Mute entry")
    }

    @Test
    fun aSingleMessageMovesFromItsOwnSection() {
        val menu = readMenu(ReadPage(message(), own))
        assertEquals(listOf(ReadMenuPart.ThisMessage, ReadMenuPart.Sender("Grace Hopper")), menu.parts())
        assertTrue(menu.first().any { it is ReadMenuEntry.Act && it.action == MailAction.Move })
    }

    @Test
    fun theUsersOwnMessageHasNoReplySenderSectionOrSpam() {
        val menu = readMenu(ReadPage(message(sender = me), own, count = 2))
        assertEquals(listOf(ReadMenuPart.ThisMessage, ReadMenuPart.Conversation), menu.parts())
        assertEquals(setOf(MailAction.Reply, MailAction.ReplyAll, MailAction.Spam), menu.withheld)
    }

    @Test
    fun mailFromADiscussionListStillOffersAReplyToTheSender() {
        val list = MailSender("Garden", "garden@lists.test")
        val menu = readMenu(ReadPage(message().copy(to = listOf(me, list)), own, newsletter = true))
        assertTrue(ReadMenuEntry.Act(MailAction.Reply) in menu.first())
        assertEquals(emptySet(), menu.withheld)
    }

    @Test
    fun aNewsletterUnsubscribesFirstUnderItsSender() {
        fun sender(listName: String?) =
            readMenu(ReadPage(message(), own, newsletter = true, listName = listName)).sections[1].entries.first()
        assertEquals(ReadMenuEntry.Act(MailAction.Unsubscribe, "Compiler news"), sender("Compiler news"))
        assertEquals(ReadMenuEntry.Act(MailAction.Unsubscribe), sender("Grace Hopper"), "The heading names it already")
    }

    @Test
    fun aNewsletterWithholdsReplies() {
        val menu = readMenu(ReadPage(message(), own, newsletter = true))
        assertEquals(setOf(MailAction.Reply, MailAction.ReplyAll), menu.withheld)
    }

    @Test
    fun aNewsletterThroughASimpleLoginAliasKeepsItsReply() {
        val alias = Delivery(alias = "shop@alias.example")
        val menu = readMenu(ReadPage(message().copy(delivery = alias), own, newsletter = true))
        assertEquals(setOf(MailAction.ReplyAll), menu.withheld)
    }

    @Test
    fun blockedImagesNameTheirSenderWhereNoHeadingDoes() {
        fun images(
            newsletter: Boolean,
            blocked: Boolean = true,
        ) = readMenu(ReadPage(message(), own, newsletter = newsletter, imagesBlocked = blocked))
            .sections
            .map { section -> section.entries.filterIsInstance<ReadMenuEntry.AlwaysShowImages>() }
        assertEquals(listOf(listOf(ReadMenuEntry.AlwaysShowImages("Grace Hopper")), emptyList()), images(false))
        assertEquals(listOf(emptyList(), listOf(ReadMenuEntry.AlwaysShowImages(null))), images(true))
        assertEquals(listOf(emptyList(), emptyList()), images(newsletter = true, blocked = false))
    }

    @Test
    fun theUsersOwnMailStillOffersToAlwaysShowItsImages() {
        listOf(false, true).forEach {
            val menu = readMenu(ReadPage(message(sender = me), own, newsletter = it, imagesBlocked = true))
            assertTrue(ReadMenuEntry.AlwaysShowImages("Ada") in menu.first(), "newsletter=$it")
        }
    }
}
