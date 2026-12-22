package com.otusfoss.mail.live

import com.otusfoss.mail.core.messages.domain.MessageFlag
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LiveActionsTest {
    @Test
    fun marksReadUnreadAndFlaggedOnTheServer() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val id = other.create(folder, SeedMail("Marks"))
            val mail = LiveMail.signedIn(server)
            val writer = mail.services.writer

            writer.mark(listOf(mail.row(folder, "Marks")), MessageFlag.Read, true)
            writer.mark(listOf(mail.row(folder, "Marks")), MessageFlag.Flagged, true)
            assertEquals(setOf("\$seen", "\$flagged"), mail.keywords(other, id))

            writer.mark(listOf(mail.row(folder, "Marks")), MessageFlag.Read, false)
            writer.mark(listOf(mail.row(folder, "Marks")), MessageFlag.Flagged, false)
            assertEquals(emptySet(), mail.keywords(other, id))
        }

    @Test
    fun movesAMailAndPutsItBack() =
        live { server ->
            val other = OtherClient(server, server.user)
            val from = other.newFolder()
            val to = other.newFolder()
            val id = other.create(from, SeedMail("Moving"))
            val mail = LiveMail.signedIn(server)
            val row = mail.row(from, "Moving")

            assertTrue(mail.services.writer.move(row, to, leaving = setOf(from)))
            assertEquals(setOf(to), other.mailboxIds(id))

            assertTrue(mail.services.writer.moveBack(row, to, returning = setOf(from)))
            assertEquals(setOf(from), other.mailboxIds(id))
        }

    @Test
    fun addsAMailToASecondFolderAndDeletesOnlyOneCopy() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val trash = other.mailbox("trash")
            val subject = unique("Twice")
            val id = other.create(folder, SeedMail(subject))
            val mail = LiveMail.signedIn(server)

            assertTrue(mail.services.writer.setInFolder(mail.row(folder, subject), trash, inFolder = true))
            assertEquals(setOf(folder, trash), other.mailboxIds(id))

            mail.services.writer.delete(listOf(mail.row(trash, subject)))
            assertEquals(setOf(folder), other.mailboxIds(id), "Deleting in Trash must keep the other copy")
        }

    @Test
    fun deletesForGoodAndEmptiesTheTrash() =
        live { server ->
            val other = OtherClient(server, server.user)
            val trash = other.mailbox("trash")
            val subject = unique("Gone")
            val gone = other.create(trash, SeedMail(subject))
            val rest = other.create(trash, List(5) { SeedMail(unique("Rest")) })
            val mail = LiveMail.signedIn(server)

            assertEquals(
                1,
                mail.services.writer
                    .delete(listOf(mail.row(trash, subject)))
                    .size,
            )
            assertNull(other.email(gone))

            val emptied = mail.services.writer.empty(mail.loginId, trash)
            assertTrue(emptied.complete)
            assertTrue(emptied.emailIds.containsAll(rest), "Only emptied ${emptied.emailIds}")
            assertEquals(emptyList(), other.emailsIn(trash))
        }

    /** More than the low limits of the `stalwart-limits` run take in one request. */
    @Test
    fun marksMovesAndDeletesMoreThanLowLimitsTakeAtOnce() =
        live { server ->
            val other = OtherClient(server, server.user)
            val from = other.newFolder()
            val trash = other.mailbox("trash")
            val ids = other.create(from, List(10) { SeedMail(unique("Many")) })
            val mail = LiveMail.signedIn(server)
            val writer = mail.services.writer

            val rows = mail.list(from).messages
            assertEquals(10, writer.mark(rows, MessageFlag.Read, true).size)
            assertTrue(other.emails(ids).all { it.names("keywords").seen })

            val moved =
                writer.setMailboxes(
                    mail.loginId,
                    ids.associateWith { setOf(from) },
                    ids.associateWith { setOf(trash) },
                )
            assertEquals(ids.toSet(), moved)
            // Other tests use Trash too, so delete only the ten made here.
            val own = mail.list(trash).messages.filter { it.subject.startsWith("Many") }
            assertEquals(10, writer.delete(own).size)
            assertEquals(emptyList(), other.emails(ids))
        }

    @Test
    fun movesSpamBackToTheInbox() =
        live { server ->
            val other = OtherClient(server, server.user)
            val junk = other.mailboxOrNew("junk", "Junk")
            val inbox = other.mailbox("inbox")
            val subject = unique("Not spam")
            val id = other.create(junk, SeedMail(subject, keywords = setOf("\$junk")))
            val mail = LiveMail.signedIn(server)

            assertTrue(mail.services.writer.notSpam(mail.row(junk, subject), inbox, keywords = true))
            assertEquals(setOf(inbox), other.mailboxIds(id))
            val keywords = mail.keywords(other, id)
            assertTrue("\$junk" !in keywords && "\$notjunk" in keywords, "Keywords are $keywords")
        }

    @Test
    fun showsWhatAnotherClientChangedSinceTheLastLoad() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val kept = other.create(folder, SeedMail("Kept"))
            val leaving = other.create(folder, SeedMail("Leaving"))
            val mail = LiveMail.signedIn(server)
            assertEquals(2, mail.list(folder).messages.size)

            other.update(kept, keywordPatch("\$seen", true))
            other.destroy(leaving)
            other.create(folder, SeedMail("Arrived"))

            val rows = mail.list(folder).messages.associateBy { it.subject }
            assertEquals(setOf("Kept", "Arrived"), rows.keys)
            assertEquals(false, rows.getValue("Kept").attributes.unread)
        }
}
