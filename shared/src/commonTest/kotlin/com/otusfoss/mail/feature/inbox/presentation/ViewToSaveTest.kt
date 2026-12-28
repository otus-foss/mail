package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.presentation.components.PreviewBody
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ViewToSaveTest {
    private val dates = DateFormatter(DateFormatPreference.YearMonthDayDashes, "en-US")
    private val unread = InboxFilters(status = ReadStatus.Unread)
    private val clients = setOf(FolderRef("ada", "clients", includeSubfolders = false))

    @Test
    fun theInboxSavesItsFiltersUnderTheirOwnNames() {
        val filters = unread.copy(quick = setOf(QuickFacet.Attachments, QuickFacet.Flagged), size = SizeFilter.Over5Mb)
        val view = assertNotNull(page().save(filters))
        assertEquals("Unread, Flagged, Attachments", view.name)
        assertEquals(filters, view.filters)
    }

    @Test
    fun nothingToSaveWithoutAFilterOrSearchText() {
        assertNull(page().save(InboxFilters()))
        assertNull(page().save(InboxFilters(), InboxSearch(query = "  ")))
    }

    @Test
    fun aFoldersPageSavesItsFolderOnceItIsKnown() {
        val view = assertNotNull(page(ListKind.Folder, "Clients", clients).save(unread))
        assertEquals("Unread, Clients", view.name)
        assertEquals(clients, view.filters.folders)
        assertNull(page(ListKind.Folder, "Clients").save(unread), "Its folders have not loaded")
    }

    @Test
    fun anInboxSearchSavesItsTextOverEveryFolder() {
        val search = InboxSearch(query = "invoice ", senders = setOf("sam@example.org"))
        val view = assertNotNull(page().save(InboxFilters(), search))
        assertEquals("invoice, sam@example.org", view.name)
        assertEquals("invoice", view.query)
        assertEquals(InboxFilters(from = setOf(SenderKey.of("sam@example.org")), allFolders = true), view.filters)
    }

    @Test
    fun aSearchOfSeveralAccountsIsNotSaved() {
        assertNull(page().save(unread, InboxSearch(query = "invoice", accounts = setOf("ada", "bo"))))
    }

    @Test
    fun aViewsPageSavesOnlyWhatDiffersFromTheView() {
        val view = SavedView("v", "Catch up", unread)
        val page = page(ListKind.View, "Catch up", searchFolders = clients)
        assertNull(page.save(unread, home = view.filters))
        val narrowed = assertNotNull(page.save(unread.with(QuickFacet.Flagged, true), home = view.filters))
        assertTrue(narrowed.filters.folders.isEmpty(), "It follows the Inbox like the view it came from")
        assertFalse(narrowed.filters.allFolders)
    }

    private fun InboxContext.save(
        filters: InboxFilters,
        search: InboxSearch? = null,
        home: InboxFilters = InboxFilters(),
    ): SavedView? = viewToSave(filters, home, InboxState(searching = search != null, initialSearch = search), dates)

    private fun page(
        kind: ListKind = ListKind.Inbox,
        title: String = "Inbox",
        searchFolders: Set<FolderRef> = emptySet(),
    ) = InboxContext(
        defaultSearch = InboxSearch(),
        title = title,
        emptyTitle = "",
        mailboxSearch = MailboxSearch(),
        pills = InboxPills(),
        onCompose = {},
        onOpenDraft = {},
        filters = null,
        filterOptions = FilterOptions(kind = kind),
        rowLook = RowLook(),
        nudge = null,
        onLoadMore = {},
        readView = ReadView {},
        previewBody = PreviewBody { _, _ -> },
        scope = null,
        quick = QuickViewContext(emptyList(), emptyList()),
        opening = null,
        categories = null,
        searchFolders = searchFolders,
    )

    @Test
    fun aSearchWithinThePagesDaysSavesTheDaysBothKeep() {
        val days = InboxFilters(date = DateFilter.Range(LocalDate(2026, 12, 10), LocalDate(2026, 12, 20)))
        val search = InboxSearch(query = "invoice", dateStart = "2026-12-15", dateEnd = "2026-12-25")
        val view = assertNotNull(page().save(days, search))
        assertEquals(DateFilter.Range(LocalDate(2026, 12, 15), LocalDate(2026, 12, 20)), view.filters.date)
    }

    @Test
    fun daysAViewCannotHoldAreNotSaved() {
        val search = InboxSearch(query = "invoice", dateStart = "2026-12-15", dateEnd = "2026-12-25")
        val earlier = DateFilter.Range(LocalDate(2026, 12, 1), LocalDate(2026, 12, 5))
        assertNull(page().save(InboxFilters(date = earlier), search), "No day is in both")
        assertNull(page().save(InboxFilters(date = DateFilter.Last7), search), "The preset moves with the clock")
    }
}
