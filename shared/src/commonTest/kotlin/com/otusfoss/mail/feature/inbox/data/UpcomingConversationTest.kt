package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** An Upcoming row is the row its folder's list shows for the conversation, whatever mail has the date. */
class UpcomingConversationTest {
    private val server = FakeMailServer(TICKET_FOLDERS)
    private val cache = InMemoryMailCache()
    private val dates = FakeListDates { add(ADA_LOGIN.id, mapOf("booking" to booking())) }
    private val plain = server.source(adaLogins(), cache)
    private val upcoming = UpcomingSource(plain, dates, { FOLDERS_BY_ID }, { TICKET_DAY }) { TimeZone.UTC }

    private fun booking() = record(0, MailDate(DateKind.Event, LocalDate(2027, 3, 11), source = DateSource.Booking))

    /** The read booking in [bookingBox], and its newer, unread answer in [replyBox]. */
    private fun conversation(
        bookingBox: String,
        replyBox: String,
    ) {
        server.add(mail("booking", 2, bookingBox, "Your room", "desk", """"${'$'}seen": true"""))
        server.add(mail("reply", 5, replyBox, "Re: Your room", "porter").replace("t-reply", "t-booking"))
    }

    private fun mail(
        id: String,
        hour: Int,
        box: String,
        subject: String,
        from: String,
        keywords: String = "",
    ) = emailAt(id, hour, box)
        .replace("\"Hi\"", "\"$subject\"")
        .replace(
            "\"keywords\": {}",
            """"keywords": {$keywords}, "preview": "From the $from",
            "from": [{"name": "$from", "email": "$from@example.ch"}]""",
        )

    private suspend fun row(query: MailQuery = MailQuery()) =
        upcoming.messages(MailScope.Upcoming, query).messages.singleOrNull()

    /** What a row shows of its mail. */
    private fun MailMessage.shown() =
        listOf(id, subject, sender.name, body, location.mailbox, attributes.unread.toString())

    private suspend fun listRow(scope: MailScope) = plain.messages(scope, MailQuery()).messages.single()

    @Test
    fun aNewerAnswerInTheInboxIsTheRowOfAnArchivedBooking() =
        runTest {
            conversation(bookingBox = "z", replyBox = "a")

            val shown = requireNotNull(row())

            assertEquals(listRow(MailScope.Inbox).shown(), shown.shown())
            assertEquals(listOf("Re: Your room", "porter", "Inbox"), shown.shown().let { listOf(it[1], it[2], it[4]) })
            assertEquals(true, shown.attributes.unread)
            assertEquals(LocalDate(2027, 3, 11), shown.placedBy?.shows?.day, "The date is the booking's")
            assertEquals(shown.id, row(MailQuery(InboxFilters(status = ReadStatus.Unread)))?.id)
            assertEquals(
                shown.shown(),
                upcoming
                    .cached(MailScope.Upcoming, MailQuery())
                    .messages
                    .single()
                    .shown(),
            )
        }

    @Test
    fun inOneFolderTheNewestMailIsTheRow() =
        runTest {
            conversation(bookingBox = "a", replyBox = "a")

            assertEquals(listRow(MailScope.Inbox).shown(), row()?.shown())
            assertEquals("reply", row()?.emailId)
        }

    @Test
    fun theFolderIsChosenBeforeTheNewestMail() =
        runTest {
            conversation(bookingBox = "a", replyBox = "z")

            assertEquals(listOf("booking", "Inbox"), row()?.let { listOf(it.emailId, it.location.mailbox) })
        }

    @Test
    fun anArchivedConversationShowsItsNewestMail() =
        runTest {
            conversation(bookingBox = "z", replyBox = "z")

            assertEquals("reply", row()?.emailId)
            assertEquals("Archive", row()?.location?.mailbox)
        }

    @Test
    fun aBookingInTrashAloneStillGivesNoRow() =
        runTest {
            conversation(bookingBox = "t", replyBox = "a")

            assertEquals(null, row())
        }

    @Test
    fun aDraftAskedForKeepsItsOwnRow() =
        runTest {
            server.add(mail("answered", 2, "a", "Your room", "desk"))
            val draft = mail("draft", 5, "r", "Re: Your room", "ada", """"${'$'}draft": true""")
            server.add(draft.replace("t-draft", "t-answered"))

            val rows = plain.rowsOf(setOf(MessageKey(ADA_LOGIN.id, "draft")), cached = false)

            assertEquals(listOf("draft"), rows.messages.map { it.emailId })
        }

    @Test
    fun aTicketOnTopOfAnArchivedConversationIsItsArchiveRow() =
        runTest {
            conversation(bookingBox = "z", replyBox = "z")

            val inbox = ticketsOnTop(plain, dates).messages(MailScope.Inbox, MailQuery()).messages

            assertEquals(listOf(listRow(MailScope.Folder("ada", "z")).id), inbox.map { it.id })
        }
}
