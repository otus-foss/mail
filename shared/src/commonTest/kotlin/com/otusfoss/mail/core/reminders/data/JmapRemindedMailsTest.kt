package com.otusfoss.mail.core.reminders.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.WaitingDraftList
import com.otusfoss.mail.core.reminders.domain.MailLookup
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.answerEach
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Instant

class JmapRemindedMailsTest {
    private val cache = InMemoryMailCache()
    private var waiting = emptyList<WaitingDraft>()
    private val drafts =
        object : WaitingDraftList {
            override suspend fun waiting(loginId: String) = waiting.filter { it.loginId == loginId }

            override suspend fun drop(id: String) = false
        }
    private val due = reminder("m1", Instant.parse("2026-10-16T12:00:00Z"))

    private fun mails(answer: (String) -> String) =
        JmapRemindedMails(
            adaConnections { body -> answerEach(body) { method, _, _ -> answer(method) } },
            cache,
            Mailboxes(cache),
            drafts,
        )

    private fun holding(vararg emails: String) =
        mails { method ->
            val list = if (method == "Mailbox/get") FOLDERS else emails.joinToString()
            """{"accountId": "d333333", "state": "s", "list": [$list]}"""
        }

    @Test
    fun mailInTheInboxIsFoundWithWhatItsNotificationShows() =
        runTest {
            val found = assertIs<MailLookup.Found>(holding(email("a")).find(due)).mail
            assertEquals(
                listOf("Grace", "Lunch", "true"),
                listOf(found.sender?.name, found.subject, "${found.inInbox}"),
            )
            assertEquals(Instant.parse("2026-10-01T09:00:00Z"), found.arrived)
        }

    @Test
    fun archivedMailIsFoundOutsideTheInbox() =
        runTest {
            assertEquals(false, assertIs<MailLookup.Found>(holding(email("r")).find(due)).mail.inInbox)
        }

    @Test
    fun deletedMailAndMailInTrashAreGone() =
        runTest {
            assertEquals(MailLookup.Gone, holding().find(due))
            assertEquals(MailLookup.Gone, holding(email("t")).find(due))
        }

    @Test
    fun aDraftIsGoneOnceItWasSent() =
        runTest {
            val draft = due.copy(draft = true)
            assertIs<MailLookup.Found>(holding(email("r", keywords = "\"\$draft\": true")).find(draft))
            assertEquals(MailLookup.Gone, holding(email("r")).find(draft))
        }

    @Test
    fun offlineTheDeviceAnswersForMailItHolds() =
        runTest {
            val offline = mails { throw IOException("offline") }
            assertEquals(MailLookup.Unknown, offline.find(due))
            cache.write(ADA_LOGIN.id) { put(CacheKind.Email, "m1", email("a")) }
            assertIs<MailLookup.Found>(offline.find(due))
        }

    @Test
    fun mailToAListNamesTheAddressItWasDeliveredTo() =
        runTest {
            val copies = """[[{"email": "secret@home"}], [{"email": "old@home"}]]"""
            val delivered = """"header:Delivered-To:asAddresses:all": $copies"""
            val found = assertIs<MailLookup.Found>(holding(email("a", more = ", $delivered")).find(due)).mail
            assertEquals(listOf("team@example.org", "secret@home"), found.recipients)
        }

    @Test
    fun aCachedRowCannotTellEveryAddressItWentTo() =
        runTest {
            cache.write(ADA_LOGIN.id) { put(CacheKind.Email, "m1", email("a")) }
            assertNull(assertIs<MailLookup.Found>(mails { throw IOException("offline") }.find(due)).mail.recipients)
        }

    @Test
    fun aMailTheServerNamesNoDeliveryHeaderForHidesNoMoreThanItsFirstAlert() =
        runTest {
            val asNull = email("a", more = """, "header:Delivered-To:asAddresses:all": null""")

            for (answered in listOf(email("a"), asNull)) {
                val found = assertIs<MailLookup.Found>(holding(answered).find(due)).mail
                assertEquals(listOf("team@example.org"), found.recipients)
            }
        }

    @Test
    fun aDraftKeptOnTheDeviceIsFoundThereUntilItIsDiscarded() =
        runTest {
            val id = "device-draft:1"
            val draft = WaitingDraft(id, Draft(ADA_LOGIN.id, subject = "Plan"), savedMillis = 0)
            val reminder = due.copy(emailId = id, draft = true)
            val offline = mails { throw IOException("offline") }
            waiting = listOf(draft)
            assertEquals("Plan", assertIs<MailLookup.Found>(offline.find(reminder)).mail.subject)
            waiting = listOf(draft.copy(discarded = true))
            assertEquals(MailLookup.Gone, offline.find(reminder))
        }

    private fun email(
        box: String,
        keywords: String = "",
        more: String = "",
    ) = """{"id": "m1", "threadId": "t1", "mailboxIds": {"$box": true}, "keywords": {$keywords}, "subject": "Lunch",
        "from": [{"name": "Grace", "email": "grace@example.org"}], "receivedAt": "2026-10-01T09:00:00Z",
        "to": [{"email": "team@example.org"}]$more}"""

    private companion object {
        const val FOLDERS =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"},
            {"id": "t", "name": "Trash", "role": "trash"}"""
    }
}
