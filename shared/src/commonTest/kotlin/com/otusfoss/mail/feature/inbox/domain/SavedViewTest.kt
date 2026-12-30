package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.FolderFailure
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.OwnAddress
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SavedViewTest {
    private val strings = InMemoryStringMapStore()
    private val store = DeviceStore(strings, SavedViewStore)
    private val clients = FolderRef("ada", "clients")

    @Test
    fun everyKindOfFilterSurvivesStoring() {
        val kinds =
            ReadStatus.entries.map { InboxFilters(status = it) } +
                QuickFacet.entries.map { InboxFilters(quick = setOf(it)) } +
                TypeFacet.entries.map { InboxFilters(types = setOf(it)) } +
                RecipientField.entries.map { InboxFilters(receivedIn = setOf(it)) } +
                SizeFilter.entries.map { InboxFilters(size = it) } +
                FilterSort.entries.map { InboxFilters(sort = it) } +
                listOf(
                    DateFilter.Any,
                    DateFilter.Today,
                    DateFilter.Last7,
                    DateFilter.Last30,
                    DateFilter.ThisYear,
                    DateFilter.Range(LocalDate(2026, 10, 12), LocalDate(2026, 10, 18)),
                ).map { InboxFilters(date = it) } +
                listOf(
                    InboxFilters(from = setOf(SenderKey("Grace", setOf("grace@example.org", "g@example.org")))),
                    InboxFilters(sentTo = setOf(OwnAddress("ada", "ada@example.org"))),
                    InboxFilters(to = setOf("sam@example.org")),
                    InboxFilters(account = "ada"),
                    InboxFilters(folders = setOf(clients, FolderRef("bo", "g", includeSubfolders = false))),
                    InboxFilters(includedBins = setOf(MailboxRole.Junk, MailboxRole.Trash), allFolders = true),
                )
        val views =
            kinds.mapIndexed { index, filters -> SavedView("$index", "View $index", filters) } +
                SearchField.entries.map { SavedView("search $it", "Search", query = "tax, 2026", field = it) }
        store.write(views.associateBy { it.id })
        assertEquals(views.toSet(), store.read().values.toSet())
    }

    @Test
    fun whatANewerVersionAddedIsLeftOutAndTheRestReads() {
        strings.write(
            mapOf(
                "v" to
                    """{"version": 9, "id": "v", "name": "Bills", "layout": "cards", "field": "Header",
                    "filters": {"status": "Unread", "quick": ["Flagged", "Snoozed"], "sort": "BySender",
                    "size": "Over1Gb", "date": {"name": "last90"}, "any": [{"status": "Read"}]}}""",
                "broken date" to
                    """{"version": 1, "id": "broken date", "name": "Trip", "query": "hotel",
                    "filters": {"date": {"from": "2026-13-45", "to": "2026-10-18"}}}""",
            ),
        )
        assertEquals(
            mapOf(
                "v" to
                    SavedView("v", "Bills", InboxFilters(ReadStatus.Unread, quick = setOf(QuickFacet.Flagged))),
                "broken date" to SavedView("broken date", "Trip", query = "hotel"),
            ),
            store.read(),
        )
    }

    @Test
    fun goneFoldersAndAccountsNarrowNothing() {
        val gone = GoneFilters(listOf(AccountFolders("ada", "Ada")))
        val filters =
            InboxFilters(
                status = ReadStatus.Unread,
                account = "bo",
                folders = setOf(clients),
                sentTo = setOf(OwnAddress("bo", "bo@example.org"), OwnAddress("ada", "ada@example.org")),
            )
        assertEquals(
            InboxFilters(status = ReadStatus.Unread, sentTo = setOf(OwnAddress("ada", "ada@example.org"))),
            filters.without(gone),
        )
    }

    @Test
    fun nothingIsGoneUntilItsAccountHasLoaded() {
        assertFalse(GoneFilters().folder(clients))
        assertFalse(GoneFilters().account("ada"))
        val failed = GoneFilters(listOf(AccountFolders("ada", "Ada", failure = FolderFailure.Invalid)))
        assertFalse(failed.folder(clients))
        assertTrue(failed.account("bo"))
    }

    @Test
    fun aSearchsPicksBecomeFilters() {
        val search =
            InboxSearch(
                query = "invoice",
                senders = setOf("sam@example.org"),
                dateStart = "2026-10-12",
                dateEnd = "2026-10-18",
                accounts = setOf("ada"),
            )
        assertEquals(
            InboxFilters(
                status = ReadStatus.Unread,
                from = setOf(SenderKey.of("sam@example.org")),
                account = "ada",
                date = DateFilter.Range(LocalDate(2026, 10, 12), LocalDate(2026, 10, 18)),
            ),
            InboxFilters(status = ReadStatus.Unread).withPicksOf(search),
        )
    }

    @Test
    fun aViewKeepsToTheFoldersOfItsPage() {
        val unread = InboxFilters(status = ReadStatus.Unread)
        val own = setOf(clients)
        assertEquals(unread, unread.placedIn(emptySet(), everywhere = false), "The Inbox needs no folders")
        assertEquals(unread.copy(folders = own), unread.placedIn(own, everywhere = false))
        val all = unread.placedIn(emptySet(), everywhere = true)
        assertEquals(MailScope.AllMail, SavedView("v", "All", all).scope(MailScope.Inbox))
        val spam = unread.copy(includedBins = setOf(MailboxRole.Junk))
        assertTrue(spam.placedIn(own, everywhere = false).allFolders)
    }
}
