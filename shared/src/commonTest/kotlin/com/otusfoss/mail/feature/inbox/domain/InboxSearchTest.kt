package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MailboxScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.settings.domain.InboxPill
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class InboxSearchTest {
    private val messages =
        listOf(
            MailMessage(
                "older",
                MailSender("Alex", "alex@example.com"),
                "Design review",
                "The prototype is ready",
                ReceivedAt("2026-10-01", "09:00"),
                MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox),
                MailAttributes(true, listOf("draft.pdf")),
            ),
            MailMessage(
                "newer",
                MailSender("Sam", "sam@example.com"),
                "Weekend plans",
                "A walk by the lake",
                ReceivedAt("2026-10-03", "10:00"),
                MailLocation("Inbox", "Personal", mailboxRole = MailboxRole.Inbox),
                MailAttributes(flagged = true),
            ),
            MailMessage(
                "archive",
                MailSender("Alex", "alex@example.com"),
                "Design notes",
                "Archived prototype",
                ReceivedAt("2026-10-02", "12:00"),
                MailLocation("Archive", "Work"),
            ),
        )

    @Test
    fun blankQueryReturnsAllMailNewestFirst() {
        assertEquals(listOf("newer", "archive", "older"), results(InboxSearch(query = "  ")))
    }

    @Test
    fun caseInsensitiveTermsCanSpanSenderSubjectAndBody() {
        assertEquals(listOf("archive", "older"), results(InboxSearch(query = " ALEX \t DESIGN  prototype ")))
        assertEquals(listOf("newer"), results(InboxSearch(query = "sam@example.com")))
    }

    @Test
    fun aFieldLimitsWhereTermsMatchAndTogglesBackToAnywhere() {
        val subject = InboxSearch(query = "design").toggled(SearchField.Subject)
        assertEquals(listOf("archive", "older"), results(subject))
        assertTrue(results(subject.copy(query = "prototype")).isEmpty())
        val body = subject.toggled(SearchField.Body)
        assertEquals(listOf("archive", "older"), results(body.copy(query = "prototype")))
        assertTrue(results(body.copy(query = "alex")).isEmpty())
        assertEquals(SearchField.Anywhere, body.toggled(SearchField.Body).field)
    }

    @Test
    fun allTermsAndAllFiltersMustMatch() {
        assertTrue(results(InboxSearch(query = "Alex lake")).isEmpty())
        val unreadWithFiles = InboxFilters(status = ReadStatus.Unread, quick = setOf(QuickFacet.Attachments))
        assertEquals(listOf("older"), results(InboxSearch(), unreadWithFiles))
        assertTrue(results(InboxSearch(query = "Weekend"), InboxFilters(status = ReadStatus.Unread)).isEmpty())
    }

    @Test
    fun aFilterPillTurnsItsFilterOnAndOff() {
        val flagged = InboxFilters().with(InboxPill.Filter.Flagged, on = true)
        assertEquals(listOf("newer"), results(InboxSearch(), flagged))
        assertEquals(InboxFilters(), flagged.with(InboxPill.Filter.Flagged, on = false))
    }

    @Test
    fun oldestFirstReversesTheOrder() {
        val all = results(InboxSearch(mailboxes = emptySet()))
        assertEquals(
            all.reversed(),
            results(InboxSearch(mailboxes = emptySet()), InboxFilters(sort = FilterSort.OldestFirst)),
        )
    }

    @Test
    fun conversationsKeepThreadsWhereBothSidesWroteAndSortByTheNewestEmail() {
        val sam = MailSender("Sam", "sam@example.com")

        fun thread(
            lastDate: String,
            exchanged: Boolean,
        ) = MailConversation(
            "t",
            2,
            ThreadEmail(sam, emptyList(), ReceivedAt(lastDate, "08:00")),
            listOf(sam),
            false,
            emptyList(),
            exchanged,
        )
        val replied = messages[0].copy(conversation = thread("2026-10-05", exchanged = true))
        val unanswered = messages[1].copy(conversation = thread("2026-10-04", exchanged = false))
        val conversations = InboxFilters(quick = setOf(QuickFacet.Conversations))
        val shown = SearchableMail(listOf(unanswered, replied)).matching(InboxSearch(), conversations)
        assertEquals(listOf("older"), shown.map { it.id })
        assertEquals(
            listOf("older", "newer"),
            SearchableMail(listOf(unanswered, replied)).matching(InboxSearch()).map {
                it.id
            },
        )
    }

    @Test
    fun explicitMailboxAndAccountScopeAreRespected() {
        assertEquals(listOf("archive", "older"), results(InboxSearch(mailboxes = emptySet(), accounts = setOf("Work"))))
        assertEquals(listOf("archive"), results(InboxSearch(mailboxes = setOf(MailboxScope(null, "Archive")))))
        assertEquals(listOf("newer"), results(InboxSearch(accounts = setOf("Personal"))))
    }

    @Test
    fun peopleAndDateFiltersCombineWithQuery() {
        assertEquals(
            listOf("older"),
            results(InboxSearch(senders = setOf("alex@example.com"), dateStart = "2026-10-01", dateEnd = "2026-10-01")),
        )
        assertTrue(
            results(
                InboxSearch(senders = setOf("sam@example.com"), dateStart = "2026-10-01", dateEnd = "2026-10-01"),
            ).isEmpty(),
        )
    }

    @Test
    fun emptySourceAndPunctuationAreHandledLiterally() {
        assertTrue(results(InboxSearch(query = ".*")).isEmpty())
    }

    @Test
    fun multipleSelectionsAreOrWithinAFilterAndAndAcrossFilters() {
        val criteria =
            InboxSearch(
                senders = setOf("alex@example.com", "sam@example.com"),
                accounts = setOf("Work", "Personal"),
                dateStart = "2026-10-01",
                dateEnd = "2026-10-03",
            )
        assertEquals(listOf("newer", "archive", "older"), results(criteria))
        assertEquals(listOf("archive", "older"), results(criteria.copy(accounts = setOf("Work"))))
        assertEquals(listOf("newer"), results(criteria.copy(dateStart = "2026-10-03")))
    }

    @Test
    fun mailboxSelectionIncludesAccountIdentity() {
        assertEquals(
            listOf("older"),
            results(InboxSearch(mailboxes = setOf(MailboxScope("Work", "Inbox", MailboxRole.Inbox)))),
        )
        assertEquals(
            listOf("newer"),
            results(InboxSearch(mailboxes = setOf(MailboxScope("Personal", "Inbox", MailboxRole.Inbox)))),
        )
    }

    @Test
    fun theInboxIsFoundByRoleNotByAFolderOfTheSameName() {
        val namedInbox = MailLocation("Inbox", "Work")
        assertTrue(MailboxScope.Inbox.matches(MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox)))
        assertTrue(!MailboxScope.Inbox.matches(namedInbox), "A folder of the user's named Inbox")
        assertTrue(MailboxScope(null, "Inbox").matches(namedInbox))
    }

    private fun results(
        search: InboxSearch,
        filters: InboxFilters = InboxFilters(),
    ): List<String> = SearchableMail(messages).matching(search, filters).map { it.id }

    @Test
    fun selectedSendersResolveNamesAndKeepUnknownAddresses() {
        val senders = selectedSenders(messages, setOf("alex@example.com", "gone@example.com"))
        assertEquals(listOf(MailSender("Alex", "alex@example.com"), MailSender("", "gone@example.com")), senders)
    }

    @Test
    fun mailboxAndAccountChoicesKeepTheirRemoteScope() {
        val default = InboxSearch(mailboxes = setOf(MailboxScope.Inbox))
        assertNull(default.copy(query = "plans").scopeToLoad(default))
        assertEquals(
            MailScope.Mailboxes(default.mailboxes, setOf("Work")),
            default.copy(accounts = setOf("Work")).scopeToLoad(default),
        )
        val withArchive = default.copy(mailboxes = default.mailboxes + MailboxScope(null, "Archive"))
        assertEquals(
            MailScope.Mailboxes(setOf(MailboxScope.Inbox, MailboxScope(null, "Archive"))),
            withArchive.scopeToLoad(default),
        )
        assertEquals(MailScope.AllMail, default.copy(mailboxes = emptySet()).scopeToLoad(default))
        val accountMailbox = setOf(MailboxScope("Work", "Inbox", MailboxRole.Inbox))
        assertEquals(
            MailScope.Mailboxes(accountMailbox),
            default.copy(mailboxes = accountMailbox).scopeToLoad(default),
        )
    }

    @Test
    fun searchScopeLoadsAllNonBinMailFromInboxAndStaysInFolderUntilOverridden() {
        val folder1 = setOf(FolderRef("ada", "f1", includeSubfolders = false))
        assertEquals(MailScope.AllMail, InboxSearch().searchScope(emptySet(), InboxFilters()))
        assertNull(InboxSearch().searchScope(folder1, InboxFilters()))
        assertEquals(
            MailScope.AllMail,
            InboxSearch().searchScope(folder1, InboxFilters(folders = folder1 + FolderRef("ada", "f2", false))),
        )
        assertEquals(MailScope.AllMail, InboxSearch().searchScope(folder1, InboxFilters(allFolders = true)))
        assertEquals(
            MailScope.Folders(setOf(MailScope.Folder("ada", "f1"))),
            InboxSearch(accounts = setOf("ada", "bo")).searchScope(folder1, InboxFilters()),
        )
        assertEquals(
            MailScope.Folders(emptySet()),
            InboxSearch(accounts = setOf("bo")).searchScope(folder1, InboxFilters()),
        )
        assertEquals(
            MailScope.AllMail,
            InboxSearch().searchScope(emptySet(), InboxFilters(includedBins = setOf(MailboxRole.Junk))),
        )
        assertEquals(
            MailScope.Mailboxes(emptySet(), setOf("Work")),
            InboxSearch(accounts = setOf("Work")).searchScope(emptySet(), InboxFilters()),
        )
    }

    @Test
    fun selectedAccountsKeepSelectionOrderAndUnknownIds() {
        val accounts = selectedAccounts(messages, setOf("Personal", "gone", "Work"))
        assertEquals(listOf("Personal", "gone", "Work"), accounts.map { it.account })
        val empty = MailLocation("", "Empty account", "empty", "empty@example.org")
        assertEquals(listOf(empty), selectedAccounts(messages, setOf("empty"), listOf(empty)))
    }

    @Test
    fun quotesHoldWordsTogether() {
        assertEquals(listOf("lake plans", "may"), InboxSearch("  \"lake   plans\" may").terms)
        assertEquals(listOf("lake plans"), InboxSearch("\u201Clake plans\u201D").terms, "As phone keyboards type them")
        assertEquals(listOf("lake plans"), InboxSearch("\u201Elake plans\u201C").terms, "As German has them")
        assertEquals(listOf("lake pl"), InboxSearch("\"lake pl").terms, "Still being typed")
        assertEquals(listOf("27\"", "monitor"), InboxSearch("27\" monitor").terms, "Inches open no phrase")
        assertEquals(emptyList(), InboxSearch("\"").terms)
        assertEquals("\"lake plans\" may", InboxSearch(" \u201Clake  plans\u201D  may").spaced.query)
    }
}
