package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * A list the user saved under a [name]: its [filters], which hold the order too, and the [query]
 * that must match in [field]. Names can repeat, so [id] tells views apart.
 */
data class SavedView(
    val id: String,
    val name: String,
    val filters: InboxFilters = InboxFilters(),
    val query: String = "",
    val field: SearchField = SearchField.Anywhere,
) {
    /** What the view's page matches while the user searches for nothing else. */
    val search: InboxSearch
        get() = InboxSearch(query = query, field = this.field)

    /** A view without a filter or search text would be another Inbox. */
    val narrows: Boolean
        get() = filters.activeCount > 0 || query.isNotBlank()

    /** The mail the filters narrow: all but Spam and Trash for a saved search of every folder, else the [inbox]'s. */
    fun scope(inbox: MailScope): MailScope = if (filters.allFolders) MailScope.AllMail else inbox

    companion object {
        @OptIn(ExperimentalUuidApi::class)
        fun newId(): String = Uuid.random().toString()
    }
}

/**
 * These filters with what [search] picked besides its text, so a view needs only filters and text.
 * The search narrows what the page shows, so its people, days and account replace the page's.
 */
fun InboxFilters.withPicksOf(search: InboxSearch): InboxFilters {
    val start = search.dateStart?.let(LocalDate.Formats.ISO::parseOrNull)
    val end = search.dateEnd?.let(LocalDate.Formats.ISO::parseOrNull) ?: start
    return copy(
        quick = if (search.withFiles) quick + QuickFacet.Attachments else quick,
        from =
            search.senders
                .map(SenderKey::of)
                .toSet()
                .ifEmpty { from },
        account = search.accounts.singleOrNull() ?: account,
        date = if (start != null && end != null) DateFilter.Range(start, end) else date,
    )
}

/**
 * These filters naming the folders their page shows, so they find the same mail on a view's page:
 * [pageFolders] while no other folder is chosen, or every folder for a search of [everywhere].
 * Without either they stay on the Inbox.
 */
fun InboxFilters.placedIn(
    pageFolders: Set<FolderRef>,
    everywhere: Boolean,
): InboxFilters =
    when {
        folders.isNotEmpty() -> copy(allFolders = false)
        hasFolderOverride -> copy(allFolders = true)
        pageFolders.isNotEmpty() -> copy(folders = pageFolders)
        else -> copy(allFolders = everywhere)
    }

/** The saved form of a [SavedView]. [version] rises when an older app could misread a view. */
@Serializable
internal data class StoredView(
    @SerialName("version") val version: Int,
    @SerialName("id") val id: String,
    @SerialName("name") val name: String,
    @SerialName("filters") val filters: StoredFilters = StoredFilters(),
    @SerialName("query") val query: String = "",
    @SerialName("field") val field: String? = null,
) {
    fun toView(): SavedView =
        SavedView(id, name, filters.toFilters(), query, enumOf<SearchField>(field) ?: SearchField.Anywhere)

    companion object {
        const val VERSION = 1

        fun of(view: SavedView): StoredView =
            StoredView(VERSION, view.id, view.name, StoredFilters.of(view.filters), view.query, view.field.name)
    }
}

/**
 * App-private storage for [SavedView]s by their id. A view belongs to no account, so removing one
 * keeps every view.
 */
object SavedViewStore : StoreSpec<String, SavedView>(
    "saved_views",
    TextCodec.Text,
    TextCodec.json(StoredView.serializer(), JmapJson).map(StoredView::toView, StoredView::of),
)
