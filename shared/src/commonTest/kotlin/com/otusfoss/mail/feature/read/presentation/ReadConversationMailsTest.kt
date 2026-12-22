package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.SpokenFor
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.presentation.MailEdit
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * The mails a conversation's date and folders are read from. The row lists `e3`, the newest, `e2`
 * and `e1`, all in the inbox; `s1` is a sent reply the row does not list.
 */
class ReadConversationMailsTest {
    private val grace = MailSender("Grace", "grace@example.org")
    private val row =
        page("e3").copy(
            conversation =
                MailConversation(
                    "t",
                    messageCount = 4,
                    last = ThreadEmail(grace, emptyList(), ReceivedAt("2027-01-03", "09:00")),
                    senders = listOf(grace),
                    answered = true,
                    members = listOf("e3", "e2", "e1").map { ThreadMember(it, setOf("inbox"), "inbox") },
                ),
        )
    private val state = ReadState(row)

    private fun page(
        id: String,
        box: String = "inbox",
    ) = MailMessage(
        "ada/$id",
        MailSender("Grace", "grace@example.org"),
        "Plans",
        "",
        ReceivedAt("2027-01-03", "09:00"),
        MailLocation("Inbox", "Ada", "ada", "ada@example.org", mailboxId = box, mailboxIds = setOf(box)),
        emailId = id,
    )

    private fun mails() =
        state
            .mailboxes(row)
            .keys
            .toList()

    /** The mail that names the date, when `e3` and `e1` each name one. */
    private fun dated(): String? {
        val folders =
            listOf(MailboxRole.Inbox, MailboxRole.Trash)
                .associate { it.wire to MessageFolder(it.wire, listOf(it.title), it) }
        val due = MailDate(DateKind.Due, LocalDate(2027, 1, 29), source = DateSource.Words("by then", 0, 2))
        return conversationDate(
            state.mailboxes(row).map { (id, boxes) -> MessageKey("ada", id) to boxes },
            folders,
            LocalDate(2027, 1, 4),
            speaksFor = { SpokenFor() },
        ) { mail -> listOfNotNull(due.takeIf { mail.emailId != "e2" }) }?.mail?.emailId
    }

    private fun take(
        id: String,
        change: (MailMessage) -> MailMessage?,
    ) = state.edits.shown(MailEdit(row, setOf(id), page = change))

    @Test
    fun aLoadThatFailedKeepsTheRowsMails() {
        assertEquals(listOf("e3", "e2", "e1"), mails())

        state.showPages(null)

        assertEquals(listOf("e3", "e2", "e1"), mails())
    }

    @Test
    fun pagesTheDeviceMayLackSomeOfKeepTheRowsMailsInOrder() {
        state.showPages(listOf(page("s1", "sent"), page("e3"), page("e1")), complete = false)

        assertEquals(listOf("s1", "e3", "e2", "e1"), mails())
    }

    @Test
    fun whatTheServersPagesLeaveOutIsGone() {
        state.showPages(listOf(page("s1", "sent"), page("e3"), page("e1")))

        assertEquals(listOf("s1", "e3", "e1"), mails())
    }

    @Test
    fun aMailMovedToTrashWhileTheStripShowsGivesTheDateToTheOlderOne() {
        state.showPages(null)
        assertEquals("e3", dated())

        take("e3") { it.copy(location = it.location.copy(mailboxIds = setOf("trash"))) }

        assertEquals("e1", dated())
    }

    @Test
    fun aPageAnEditTookAwayDoesNotComeBackFromTheRow() {
        state.showPages(listOf(page("e3"), page("e1")), complete = false)

        take("e3") { null }

        assertEquals(listOf("e2", "e1"), mails())
    }
}
