package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.core.settings.presentation.title
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.ListKind
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.domain.spaced
import org.jetbrains.compose.resources.DrawableResource

/**
 * What a list page calls itself, by [title], [searchPrompt], and when it is empty by [emptyTitle] and
 * [emptyHint], what its search starts from and can widen to, its row of [pills], the filters it opens with, the
 * [kind] of list that decides which filters it offers, and the [categories] that sort its mail into
 * pills, null on a page that shows none. [emptyIcon] stands over [emptyTitle].
 */
data class ListBase(
    val title: String,
    val emptyTitle: String,
    val defaultSearch: InboxSearch,
    val mailboxSearch: MailboxSearch,
    val pills: InboxPills,
    val startingFilters: InboxFilters = InboxFilters(),
    val kind: ListKind = ListKind.Folder,
    val categories: InboxCategories? = null,
    val searchPrompt: String = "Search $title",
    val emptyHint: String = NEW_MAIL_HINT,
    val emptyIcon: DrawableResource = Res.drawable.symbol_inbox,
    /** What Reset and Clear return the filters to. */
    val homeFilters: InboxFilters = InboxFilters(),
) {
    /** What the page searches for before the user does, such as a saved view's text; null on a page without one. */
    val ownSearch: InboxSearch?
        get() = defaultSearch.spaced.takeIf { it.query.isNotEmpty() }

    companion object {
        /**
         * The Inbox. Search starts across all non-bin mail and prompts "Search mail". Categories
         * sort its mail while on.
         */
        fun inbox(
            pills: InboxPills,
            mailboxSearch: MailboxSearch,
            categories: InboxCategories,
        ): ListBase =
            ListBase(
                title = MailboxRole.Inbox.title,
                emptyTitle = "Your inbox is empty",
                defaultSearch = InboxSearch(mailboxes = emptySet()),
                mailboxSearch = mailboxSearch,
                pills = pills,
                kind = ListKind.Inbox,
                categories = categories.takeIf { it.enabled },
                searchPrompt = SEARCH_MAIL,
            )

        /**
         * A folder's page shows only the filter pills of [pills] that its [kind] offers: folder
         * pills would leave the folder.
         */
        fun folder(
            name: String,
            pills: List<InboxPill>,
            kind: ListKind = ListKind.Folder,
            startingFilters: InboxFilters = InboxFilters(),
        ): ListBase =
            ListBase(
                title = name,
                emptyTitle = "$name is empty",
                defaultSearch = InboxSearch(mailboxes = emptySet()),
                mailboxSearch = MailboxSearch(),
                pills = InboxPills(pills.filterIsInstance<InboxPill.Filter>().filter(kind::offers)),
                startingFilters = startingFilters,
                kind = kind,
            )

        /** Conversations, which opens on conversations only. */
        fun conversations(pills: List<InboxPill>): ListBase =
            folder(
                checkNotNull(SidebarPin.Conversations.title),
                pills,
                ListKind.Conversations,
                InboxFilters(quick = setOf(QuickFacet.Conversations)),
            )

        /** Reminders, whose mail is in any folder, so its search starts across all non-bin mail like the Inbox's. */
        fun reminders(pills: List<InboxPill>): ListBase =
            folder(checkNotNull(SidebarPin.Reminders.title), pills).copy(
                emptyTitle = "No reminders",
                emptyHint = "Mail you set a reminder for will appear here.",
                searchPrompt = SEARCH_MAIL,
            )

        /** Upcoming, whose mail is in any folder, in the order of its dates. Its search looks through the page. */
        fun upcoming(pills: List<InboxPill>): ListBase =
            folder(checkNotNull(SidebarPin.Upcoming.title), pills, ListKind.Upcoming).copy(
                emptyTitle = "Nothing coming up",
                emptyHint = "Dates from your mail will appear here.",
                emptyIcon = Res.drawable.symbol_event,
            )

        /** The page of the saved [view], which opens on its filters and search text and returns to them. */
        fun view(
            view: SavedView,
            pills: List<InboxPill>,
        ): ListBase =
            folder(view.name, pills, ListKind.View, view.filters)
                .copy(defaultSearch = view.search, homeFilters = view.filters)

        private const val SEARCH_MAIL = "Search mail"
    }
}

/**
 * Every account's inbox, and Sent: Conversations keeps threads where the user and someone else
 * both wrote. Sent lists what the user sent whether or not anyone answered.
 */
val conversationsScope: MailScope = MailScope.Roles(listOf(MailboxRole.Inbox, MailboxRole.Sent))

/**
 * What the Inbox page loads: every account's inbox, the chosen system folders under the app's
 * names, and the user's own folders when chosen.
 */
fun InboxContents.mailScope(): MailScope =
    if (roles.size == 1 && !ownFolders) {
        MailScope.Inbox
    } else {
        MailScope.Roles(roles, ownFolders)
    }
