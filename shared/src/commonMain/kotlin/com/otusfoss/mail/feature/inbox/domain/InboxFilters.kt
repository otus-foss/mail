package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddress
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import com.otusfoss.mail.core.settings.domain.InboxPill

/**
 * What a page's list is narrowed to. The quick pills and the filter panel edit the same value.
 * [status], each of [quick] and [types], and each other choice must all hold. [from] senders,
 * [sentTo] and [to] recipients, and [folders] each match any of their choices. Recipients match
 * in the [receivedIn] fields. A null [account] reads every login.
 */
data class InboxFilters(
    val status: ReadStatus = ReadStatus.All,
    val quick: Set<QuickFacet> = emptySet(),
    val types: Set<TypeFacet> = emptySet(),
    val from: Set<SenderKey> = emptySet(),
    val sentTo: Set<OwnAddress> = emptySet(),
    val to: Set<String> = emptySet(),
    val receivedIn: Set<RecipientField> = RecipientField.Default,
    val account: String? = null,
    val folders: Set<FolderRef> = emptySet(),
    /** Spam or Trash roles added alongside all folders when [folders] is empty. */
    val includedBins: Set<MailboxRole> = emptySet(),
    /**
     * Every folder instead of the folder page's own while [folders] is empty. Only a search
     * started on a folder page or folder pill sets it, and closing the search clears it.
     */
    val allFolders: Boolean = false,
    val date: DateFilter = DateFilter.Any,
    val size: SizeFilter = SizeFilter.Any,
    val sort: FilterSort = FilterSort.NewestFirst,
) {
    /** How many choices differ from the defaults, one per pill the row shows; the order is not one. */
    val activeCount: Int
        get() =
            listOf(quick, types, from, sentTo, to).sumOf { it.size } +
                folderPills +
                listOf(
                    status != ReadStatus.All,
                    account != null,
                    receivedIn != RecipientField.Default,
                    date != DateFilter.Any,
                    size != SizeFilter.Any,
                ).count { it }

    /** Nothing narrows the list, and it is newest first. */
    val isDefault: Boolean
        get() = this == InboxFilters()

    /** Whether folders, all folders, or an added Spam or Trash replace the page's own folders. */
    val hasFolderOverride: Boolean
        get() = folders.isNotEmpty() || allFolders || includedBins.isNotEmpty()

    /** The choices that decide which folders are read; Awaiting reply adds Sent. */
    private val folderChoice: InboxFilters
        get() =
            InboxFilters(
                quick = quick.intersect(setOf(QuickFacet.AwaitingReply)),
                folders = folders,
                includedBins = includedBins,
                allFolders = allFolders,
            )

    /**
     * Whether rows shown under [previous] that meet these filters are right under them too: they come
     * from folders these also read, in the same order.
     */
    fun canNarrow(previous: InboxFilters): Boolean =
        sort == previous.sort && previous.folderChoice in setOf(InboxFilters(), folderChoice)

    // The chosen folders count one each; all folders and added bins share one pill.
    private val folderPills: Int
        get() =
            when {
                folders.isNotEmpty() -> folders.size
                hasFolderOverride -> 1
                else -> 0
            }

    /** Whether a choice is on that only the loaded threads can tell, so the server cannot count it. */
    val clientOnly: Boolean
        get() = quick.any { it.clientOnly } || types.any { it.clientOnly }

    /** Every address of the chosen senders. */
    val fromAddresses: Set<String>
        get() = from.flatMap { it.addresses }.toSet()

    fun has(facet: QuickFacet): Boolean = facet in quick

    fun with(
        facet: QuickFacet,
        on: Boolean,
    ): InboxFilters = copy(quick = if (on) quick + facet else quick - facet)

    fun has(facet: TypeFacet): Boolean = facet in types

    fun with(
        facet: TypeFacet,
        on: Boolean,
    ): InboxFilters = copy(types = if (on) types + facet else types - facet)

    /** These filters with recipients looked up in [field] or not; the last field stays on. */
    fun withField(
        field: RecipientField,
        on: Boolean,
    ): InboxFilters = copy(receivedIn = (if (on) receivedIn + field else receivedIn - field).ifEmpty { receivedIn })

    /** Whether the row pill's filter is on: Unread is the status, the others quick filters. */
    fun has(pill: InboxPill.Filter): Boolean = pill.quick?.let(::has) ?: (status == ReadStatus.Unread)

    fun with(
        pill: InboxPill.Filter,
        on: Boolean,
    ): InboxFilters = pill.quick?.let { with(it, on) } ?: copy(status = if (on) ReadStatus.Unread else ReadStatus.All)

    /** Only [ref]'s folder, a different subfolder choice of the same folder replacing it. */
    fun withFolder(
        ref: FolderRef,
        on: Boolean,
    ): InboxFilters {
        val others = folders.filterNot { it.loginId == ref.loginId && it.mailboxId == ref.mailboxId }.toSet()
        return copy(
            folders = if (on) others + ref else others,
            includedBins = if (on) emptySet() else includedBins,
        )
    }

    /**
     * Whether [message] meets the choices the server cannot check: the reply state and two-sided
     * threads, read from its conversation, and calendar invites. Messages without a conversation
     * meet none of the thread choices.
     */
    fun keepsLoaded(message: MailMessage): Boolean {
        val conversation = message.conversation
        return quick.filter { it.clientOnly }.all { facet ->
            when (facet) {
                QuickFacet.NeedsMyReply -> conversation?.needsMyReply == true
                QuickFacet.AwaitingReply -> conversation?.awaitingReply == true
                QuickFacet.Conversations -> conversation?.exchanged == true
                else -> true
            }
        } && (TypeFacet.CalendarInvites !in types || message.attributes.invite)
    }
}

/**
 * These filters with an untouched folder choice spelled out as [defaults], the folders a search
 * on a folder page starts from, so the folder picker shows them ticked.
 */
fun InboxFilters.withDefaultFolders(defaults: Set<FolderRef>): InboxFilters =
    if (defaults.isNotEmpty() && !hasFolderOverride) copy(folders = defaults) else this

/**
 * The inverse of [withDefaultFolders]: exactly [defaults] becomes the untouched choice again, and
 * no folder at all on a page with [defaults] becomes every folder.
 */
fun InboxFilters.withoutDefaultFolders(defaults: Set<FolderRef>): InboxFilters =
    when {
        // Without defaults the picker cannot turn all folders on, so a saved view's choice stays.
        defaults.isEmpty() -> this

        folders == defaults -> copy(folders = emptySet(), allFolders = false)

        else -> copy(allFolders = folders.isEmpty())
    }

/** These filters back on the page's own folders, without added Spam or Trash. */
fun InboxFilters.withoutFolderOverride(): InboxFilters =
    copy(folders = emptySet(), includedBins = emptySet(), allFolders = false)

/** Includes or excludes Spam or Trash alongside all folders; ignores non-bin roles. */
fun InboxFilters.withBin(
    role: MailboxRole,
    on: Boolean,
): InboxFilters = if (!role.isBin) this else copy(includedBins = if (on) includedBins + role else includedBins - role)

/** The quick filter a row pill turns on; null for Unread, which sets the status. */
internal val InboxPill.Filter.quick: QuickFacet?
    get() =
        when (this) {
            InboxPill.Filter.Unread -> null
            InboxPill.Filter.Attachments -> QuickFacet.Attachments
            InboxPill.Filter.Flagged -> QuickFacet.Flagged
            InboxPill.Filter.Conversations -> QuickFacet.Conversations
        }
