package com.otusfoss.mail.live

import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import org.junit.Assume.assumeFalse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

class LiveListingTest {
    @Test
    fun listsAFolderNewestFirstAndLoadsTheNextPage() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val start = Clock.System.now()
            other.create(folder, (1..60).map { SeedMail("Mail $it", receivedAt = start - (60 - it).minutes) })
            val mail = LiveMail.signedIn(server)
            val scope = MailScope.Folder(mail.loginId, folder)

            val first = mail.list(folder)
            assertEquals((60 downTo 11).map { "Mail $it" }, first.messages.map { it.subject })
            assertTrue(first.hasMore)

            val all = mail.services.mail.more(scope, MailQuery())
            assertEquals((60 downTo 1).map { "Mail $it" }, all.messages.map { it.subject })
            assertTrue(!all.hasMore)
        }

    @Test
    fun oldestFirstLoadsTheOldestPage() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val start = Clock.System.now()
            other.create(folder, (1..60).map { SeedMail("Mail $it", receivedAt = start - (60 - it).minutes) })
            val mail = LiveMail.signedIn(server)

            // The page always lists newest first and the screen reorders it, so the sort picks which mail it holds.
            val oldest = mail.list(folder, MailQuery(InboxFilters(sort = FilterSort.OldestFirst)))
            assertEquals((50 downTo 1).map { "Mail $it" }, oldest.messages.map { it.subject })
            assertTrue(oldest.hasMore)
        }

    @Test
    fun countsWhatAFilterKeeps() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            other.create(folder, listOf(SeedMail("Read", keywords = setOf(Keywords.SEEN)), SeedMail("Unread")))
            val mail = LiveMail.signedIn(server)

            val unread = MailQuery(InboxFilters(status = ReadStatus.Unread))
            assertEquals(1L, mail.services.mail.count(MailScope.Folder(mail.loginId, folder), unread))
        }

    @Test
    fun aReplyAndItsOriginalAreOneRow() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val original = SeedMail("Picnic plans", receivedAt = Clock.System.now() - 5.minutes)
            other.create(folder, original)
            other.create(folder, SeedMail("Re: Picnic plans", replyTo = original.messageId))
            val mail = LiveMail.signedIn(server)

            val rows = mail.list(folder).messages
            assertEquals(1, rows.size, "Rows: ${rows.map { it.subject }}")
            assertEquals(2, rows.single().conversation?.messageCount)
        }

    @Test
    fun filtersOnTheServer() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            other.create(
                folder,
                listOf(
                    SeedMail("unread from alan", from = "alan@example.org"),
                    SeedMail("read", keywords = setOf(Keywords.SEEN)),
                    SeedMail("flagged", keywords = setOf(Keywords.SEEN, Keywords.FLAGGED)),
                    SeedMail("forwarded", keywords = setOf(Keywords.SEEN, Keywords.FORWARDED)),
                    SeedMail("to joan", to = "joan@example.org", keywords = setOf(Keywords.SEEN)),
                ),
            )
            val mail = LiveMail.signedIn(server)

            suspend fun kept(filters: InboxFilters): List<String> =
                mail
                    .list(folder, MailQuery(filters))
                    .messages
                    .map { it.subject }
                    .sorted()

            // Stalwart indexes addresses a moment after a mail arrives, the last one seeded last.
            eventually { kept(InboxFilters(to = setOf("joan@example.org"))).takeIf { it.isNotEmpty() } }
            assertEquals(listOf("unread from alan"), kept(InboxFilters(status = ReadStatus.Unread)))
            assertEquals(4, kept(InboxFilters(status = ReadStatus.Read)).size)
            assertEquals(listOf("flagged"), kept(InboxFilters(quick = setOf(QuickFacet.Flagged))))
            assertEquals(listOf("forwarded"), kept(InboxFilters(quick = setOf(QuickFacet.Forwarded))))
            val alan = SenderKey("Alan", setOf("alan@example.org"))
            assertEquals(listOf("unread from alan"), kept(InboxFilters(from = setOf(alan))))
            assertEquals(listOf("to joan"), kept(InboxFilters(to = setOf("joan@example.org"))))
        }

    @Test
    fun filtersBySizeAndAttachment() =
        live { server ->
            assumeFalse("The low upload limit refuses a mail this large", server.limits)
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            val blob = other.connection.upload(other.account(), "a,b\n1,2\n".encodeToByteArray(), "text/csv")
            other.create(
                folder,
                listOf(
                    SeedMail("small"),
                    SeedMail("large", body = "A line of a long report.\n".repeat(50_000)),
                    SeedMail("with a file", attachment = SeedFile(blob.blobId, "numbers.csv", "text/csv")),
                ),
            )
            val mail = LiveMail.signedIn(server)

            val large = mail.list(folder, MailQuery(InboxFilters(size = SizeFilter.Over1Mb)))
            assertEquals(listOf("large"), large.messages.map { it.subject })
            val files = mail.list(folder, MailQuery(InboxFilters(quick = setOf(QuickFacet.Attachments))))
            assertEquals(listOf("with a file"), files.messages.map { it.subject })
        }

    @Test
    fun findsNewslettersByTheirListHeader() =
        live { server ->
            val other = OtherClient(server, server.user)
            val folder = other.newFolder()
            other.create(folder, listOf(SeedMail("Weekly news", listId = "news.example.org"), SeedMail("A letter")))
            val mail = LiveMail.signedIn(server)

            val newsletters = InboxFilters(types = setOf(TypeFacet.Newsletters))
            val found = eventually { mail.list(folder, MailQuery(newsletters)).messages.takeIf { it.isNotEmpty() } }
            assertEquals(listOf("Weekly news"), found.orEmpty().map { it.subject })
        }
}
