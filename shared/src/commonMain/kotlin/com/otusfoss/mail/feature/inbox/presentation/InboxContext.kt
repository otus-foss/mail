package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.ListNudge
import com.otusfoss.mail.core.messages.presentation.ListStrip
import com.otusfoss.mail.core.messages.presentation.components.MailScopeSwitch
import com.otusfoss.mail.core.settings.presentation.FolderPillOption
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.core.settings.presentation.title
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.presentation.components.PreviewBody
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import org.jetbrains.compose.resources.DrawableResource

/**
 * What a message list shows by default, how it names itself, which other mailboxes its search
 * can load, its row of pills, and what its page wires in, such as the Read view and filters.
 */
data class InboxContext(
    val defaultSearch: InboxSearch,
    /** The page's name, such as "Inbox" or a folder's, which its search prompt and account switcher show. */
    val title: String,
    val emptyTitle: String,
    /** What will show on the page, said under [emptyTitle]. */
    val emptyHint: String = NEW_MAIL_HINT,
    val emptyIcon: DrawableResource = Res.drawable.symbol_inbox,
    val mailboxSearch: MailboxSearch,
    val pills: InboxPills,
    /** Opens a draft for a new message, reply, or forward. */
    val onCompose: (ComposeRequest) -> Unit,
    /** Opens a saved draft's row in Write, where a tap on any other row opens Read. */
    val onOpenDraft: (MailMessage) -> Unit,
    /** The page's filters, which outlive the screen; null keeps them with the screen. */
    val filters: InboxFilterState?,
    val filterOptions: FilterOptions,
    /** How rows look: the Mail list settings and the user's own addresses. */
    val rowLook: RowLook,
    /** The folder color nudge above the first row; null shows none. */
    val nudge: ListNudge?,
    /** Loads the feed's next page, which the list asks for as it scrolls near its end. */
    val onLoadMore: () -> Unit,
    /** The Read view of an opened row, over the list. */
    val readView: ReadView,
    /** The body in the preview a held row opens over the list. */
    val previewBody: PreviewBody,
    /** Whose mail the page shows, which the account stack opens; null shows no stack. */
    val scope: MailScopeSwitch?,
    /** What pulling the control panel down shows. */
    val quick: QuickViewContext,
    /** A row the app asks the list to open, such as a tapped notification's message; null for none. */
    val opening: OpenRequest?,
    /** The Inbox's categories, which sort the page's own mail into pills; null on a page that shows none. */
    val categories: InboxCategories?,
    /** The folder pill the screen shows in place of the page's own mail; none until the user picks one. */
    val folderPill: FolderPillOption? = null,
    /** Opens the page of the shared folder at a lower-case path; null while no account has that folder. */
    val folderPage: (key: List<String>) -> (() -> Unit)? = { null },
    /** The search pill's prompt, such as "Search mail" on Inbox or "Search <folder>" on a folder page. */
    val searchPrompt: String = "Search $title",
    /** Folders a search starts scoped to on this page; empty on Inbox to search all non-bin mail. */
    val searchFolders: Set<FolderRef> = emptySet(),
    /** Saves what the list shows as a view; null where views are not kept. */
    val views: ViewActions? = null,
    /** What the header's chevron does, for screen readers: it opens the sidebar, or goes back. */
    val navigationLabel: String = "Open navigation",
    /** Where the screen tells which rows it needs when it comes back; see [ListPlace]. */
    val place: ListPlace = ListPlace { emptyList() },
    /** Strips above the first row, such as one for each account that is out of office. */
    val strips: List<ListStrip> = emptyList(),
) {
    val allowsMailboxSelection: Boolean
        get() = folderPill == null && defaultSearch.mailboxes.isNotEmpty()
}

/** What the filter panel does with views: [onSave] keeps a new one, and [onEdit] opens the page's own, if it is one. */
class ViewActions(
    val onSave: (SavedView) -> Unit,
    val onEdit: (() -> Unit)? = null,
)

/** Asks a list to open the row [id] as if it were tapped; [taken] runs once the list has. */
class OpenRequest(
    val id: String,
    val taken: () -> Unit,
)

/** What a page of incoming mail says while it is empty. */
internal const val NEW_MAIL_HINT = "New messages will appear here."
