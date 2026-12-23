package com.otusfoss.mail

import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.messages.presentation.ListNudge
import com.otusfoss.mail.core.messages.presentation.ListStrip
import com.otusfoss.mail.core.messages.presentation.components.MailScopeSwitch
import com.otusfoss.mail.core.settings.domain.QuickViewModule
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.FilterOptions
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.MailboxSearch
import com.otusfoss.mail.feature.inbox.presentation.OpenRequest
import com.otusfoss.mail.feature.inbox.presentation.QuickViewContext
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.ViewActions
import com.otusfoss.mail.feature.inbox.presentation.components.PreviewBody
import com.otusfoss.mail.feature.inbox.presentation.components.ReadView
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.presentation.ArchivedNewsletters
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.ReadEffects
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import com.otusfoss.mail.feature.read.presentation.ReadFolders
import com.otusfoss.mail.feature.read.presentation.ReadLoads
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadReplies
import com.otusfoss.mail.feature.read.presentation.ReadSender
import com.otusfoss.mail.feature.read.presentation.ReadServices
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

@DslMarker
internal annotation class ContextDsl

/**
 * An Inbox page's inputs for a test: the unified inbox with nothing wired, until the block sets
 * what the test needs, such as `onCompose` or `filters`.
 */
internal fun inboxContext(block: InboxContextBuilder.() -> Unit = {}): InboxContext =
    InboxContextBuilder()
        .apply(block)
        .build()

/** The Read view's inputs for a test: no pages, folders, services, or files until the block sets them. */
internal fun readContext(block: ReadContextBuilder.() -> Unit = {}): ReadContext =
    ReadContextBuilder()
        .apply(block)
        .build()

@ContextDsl
internal class InboxContextBuilder {
    var defaultSearch = InboxSearch()
    var title = "Inbox"
    var emptyTitle = "Your inbox is empty"
    var emptyHint = "New messages will appear here."
    var emptyIcon = Res.drawable.symbol_inbox
    var mailboxSearch = MailboxSearch()
    var pills = InboxPills()
    var onCompose: (ComposeRequest) -> Unit = {}
    var onOpenDraft: (MailMessage) -> Unit = {}
    var filters: InboxFilterState? = null
    var filterOptions = FilterOptions()
    var rowLook = RowLook()
    var nudge: ListNudge? = null
    var onLoadMore: () -> Unit = {}
    var readView = ReadView {}
    var previewBody = PreviewBody { _, _ -> }
    var scope: MailScopeSwitch? = null
    var quick = QuickViewContext(QuickViewModule.Defaults, targets = emptyList())
    var opening: OpenRequest? = null
    var categories: InboxCategories? = null
    var searchPrompt: String? = null
    var searchFolders: Set<FolderRef> = emptySet()
    var views: ViewActions? = null
    var strips: List<ListStrip> = emptyList()

    fun build(): InboxContext =
        InboxContext(
            defaultSearch = defaultSearch,
            title = title,
            emptyTitle = emptyTitle,
            emptyHint = emptyHint,
            emptyIcon = emptyIcon,
            mailboxSearch = mailboxSearch,
            pills = pills,
            onCompose = onCompose,
            onOpenDraft = onOpenDraft,
            filters = filters,
            filterOptions = filterOptions,
            rowLook = rowLook,
            nudge = nudge,
            onLoadMore = onLoadMore,
            readView = readView,
            previewBody = previewBody,
            scope = scope,
            quick = quick,
            opening = opening,
            categories = categories,
            searchPrompt = searchPrompt ?: if (title == "Inbox") "Search mail" else "Search $title",
            searchFolders = searchFolders,
            views = views,
            strips = strips,
        )
}

/** Checks links against the endings the demo mails use, without reading the bundled list. */
internal val demoLinks = LinkCheck(PublicSuffixDomainResolver { "com\nexample" }::site)

@ContextDsl
internal class ReadContextBuilder {
    var pages = ConversationMessages { null }
    var folders = ReadFolders(of = { emptyList() }, cameFrom = { emptySet() }, newFolder = null)
    var privacy =
        ReadPrivacy(
            setting = { RemoteImages.Always },
            allowed = { emptyList() },
            known = KnownPeople { emptySet() },
            allowSender = {},
        )
    var services =
        ReadServices(
            newsletters = null,
            headers = null,
            edits = null,
            person = null,
            files = ReadFiles(downloads = null, saved = null, printer = null),
            categories = null,
            sender = ReadSender(blocks = null),
        )
    var effects = ReadEffects(ToastState(), launch = {}, ArchivedNewsletters())
    var display =
        ReadDisplay(showQuotes = { false }, zen = { false }, setZen = {})
    var own = OwnAddresses(emptyMap())
    var loadContent: (MailMessage) -> Flow<MessageContent?> = { flowOf(null) }
    var onCompose: (ComposeRequest) -> Unit = {}

    fun build(): ReadContext =
        ReadContext(
            ReadLoads(pages, loadContent, demoLinks),
            folders,
            privacy,
            services,
            effects,
            display,
            ReadReplies(own, onCompose),
        )
}
