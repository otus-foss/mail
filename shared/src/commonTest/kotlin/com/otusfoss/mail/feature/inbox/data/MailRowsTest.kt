package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rows of single mails, wherever they are, as the Inbox asks for them after its own load. */
class MailRowsTest {
    private val server = FakeMailServer(FOLDERS, emailAt("m1", 9))
    private val source = server.source(adaLogins(), InMemoryMailCache())

    private fun mails(
        vararg ids: String,
        login: String = ADA_LOGIN.id,
    ) = ids.map { MessageKey(login, it) }.toSet()

    private suspend fun listedRows(vararg ids: String) = source.rowsOf(mails(*ids), cached = false, listed = true)

    private fun InboxSnapshot.ids() = messages.map { it.emailId }

    private fun requests() = server.calls("Email/changes").size + server.fetchedIds().size

    @Test
    fun aListThatHoldsEveryMailAsksTheServerNothing() =
        runTest {
            source.messages(MailScope.Inbox, MailQuery())
            val before = requests()

            assertEquals(listOf("m1"), listedRows("m1").ids())
            assertEquals(before, requests())
        }

    @Test
    fun onlyMailTheDeviceLacksIsAskedForAndOnlyOnce() =
        runTest {
            server.add(emailAt("old", 1, "r"))
            server.add(emailAt("binned", 2, "t"))
            source.messages(MailScope.Inbox, MailQuery())

            val found = listedRows("old", "binned", "gone")

            assertEquals(listOf("old"), found.ids(), "Mail in Trash alone gives no row")
            assertEquals(mails("gone"), found.gone)
            val before = requests()
            assertEquals(listOf("old"), listedRows("old", "binned").ids())
            assertEquals(before, requests(), "Mail in Trash is on the device, so it is not asked for again")
        }

    @Test
    fun aFailedRequestSaysNothingAboutItsMail() =
        runTest {
            source.messages(MailScope.Inbox, MailQuery())
            server.down = true

            val found = listedRows("m1", "gone")

            assertEquals(listOf("m1"), found.ids())
            assertEquals(emptySet(), found.gone)
        }

    @Test
    fun mailShowsFromTheFolderThatCountsMostAndSentComesLast() =
        runTest {
            server.add(emailAt("filed", 1, "s").replace(""""s": true""", """"s": true, "r": true"""))
            server.add(emailAt("archived", 2, "z").replace(""""z": true""", """"z": true, "r": true"""))
            server.add(emailAt("back", 3, "z").replace(""""z": true""", """"z": true, "a": true"""))
            source.messages(MailScope.Inbox, MailQuery())

            val rows = listedRows("filed", "archived", "back").messages.associate { it.emailId to it.location.mailbox }

            assertEquals(mapOf("filed" to "Receipts", "archived" to "Archive", "back" to "Inbox"), rows)
        }

    @Test
    fun twoMailsOfOneConversationGiveOneRow() =
        runTest {
            server.add(emailAt("t1", 1, "r"))
            server.add(emailAt("t2", 2, "r").replace("t-t2", "t-t1"))

            val found = source.rowsOf(mails("t1", "t2"), cached = false)

            assertEquals(listOf("t2"), found.ids())
        }

    @Test
    fun eachLoginAnswersForItsOwnMail() =
        runTest {
            val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
            val both = server.source(adaLogins(work), InMemoryMailCache())

            val found = both.rowsOf(mails("m1") + mails("m1", login = "work"), cached = false)

            assertEquals(setOf(ADA_LOGIN.id, "work"), found.messages.map { it.location.accountId }.toSet())
        }

    @Test
    fun anAccountThatCannotBeReachedLeavesTheOthersTheirRows() =
        runTest {
            val work = JmapLogin("work", ADA_LOGIN.sessionUrl, ADA_LOGIN.username, "Work")
            val logins = adaLogins().apply { save(work, "no longer the password") }
            val both = server.source(logins, InMemoryMailCache())

            val found = both.rowsOf(mails("m1") + mails("m1", login = "work"), cached = false)

            assertEquals(listOf(ADA_LOGIN.id), found.messages.map { it.location.accountId })
            assertEquals(emptySet(), found.gone, "Nothing is known about mail of an account that did not answer")
        }

    private companion object {
        const val FOLDERS =
            """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"},
            {"id": "s", "name": "Sent", "role": "sent"}, {"id": "z", "name": "Archive", "role": "archive"},
            {"id": "t", "name": "Trash", "role": "trash"}"""
    }
}
