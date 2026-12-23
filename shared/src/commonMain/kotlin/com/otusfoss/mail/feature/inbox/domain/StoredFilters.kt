package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.DateFilter
import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.FolderRef
import com.otusfoss.mail.core.messages.domain.OwnAddress
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RecipientField
import com.otusfoss.mail.core.messages.domain.SenderKey
import com.otusfoss.mail.core.messages.domain.SizeFilter
import com.otusfoss.mail.core.messages.domain.TypeFacet
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * [InboxFilters] as saved views and page state keep them. Choices are stored by their enum name,
 * so renaming one loses it from saved views. A choice this version does not know, or a date it
 * cannot read, is left out and the rest still reads; missing fields read as the default.
 */
@Serializable
internal data class StoredFilters(
    @SerialName("status") val status: String? = null,
    @SerialName("quick") val quick: List<String> = emptyList(),
    @SerialName("types") val types: List<String> = emptyList(),
    @SerialName("from") val from: List<StoredSender> = emptyList(),
    @SerialName("sentTo") val sentTo: List<StoredAddress> = emptyList(),
    @SerialName("to") val to: List<String> = emptyList(),
    @SerialName("receivedIn") val receivedIn: List<String>? = null,
    @SerialName("account") val account: String? = null,
    @SerialName("folders") val folders: List<StoredFolder> = emptyList(),
    @SerialName("includedBins") val includedBins: List<String> = emptyList(),
    @SerialName("allFolders") val allFolders: Boolean = false,
    @SerialName("date") val date: StoredDate? = null,
    @SerialName("size") val size: String? = null,
    @SerialName("sort") val sort: String? = null,
) {
    fun toFilters(): InboxFilters =
        InboxFilters(
            status = enumOf<ReadStatus>(status) ?: ReadStatus.All,
            quick = quick.enums(),
            types = types.enums(),
            from = from.filter { it.addresses.isNotEmpty() }.map { SenderKey(it.name, it.addresses.toSet()) }.toSet(),
            sentTo = sentTo.map { OwnAddress(it.login, it.address) }.toSet(),
            to = to.toSet(),
            receivedIn = receivedIn?.enums() ?: RecipientField.Default,
            account = account,
            folders = folders.map { FolderRef(it.login, it.folder, it.subfolders) }.toSet(),
            includedBins = includedBins.enums<MailboxRole>().filter { it.isBin }.toSet(),
            allFolders = allFolders,
            date = date?.toFilter() ?: DateFilter.Any,
            size = enumOf<SizeFilter>(size) ?: SizeFilter.Any,
            sort = enumOf<FilterSort>(sort) ?: FilterSort.NewestFirst,
        )

    companion object {
        fun of(filters: InboxFilters): StoredFilters =
            StoredFilters(
                status = filters.status.name,
                quick = filters.quick.map { it.name },
                types = filters.types.map { it.name },
                from = filters.from.map { StoredSender(it.name, it.addresses.toList()) },
                sentTo = filters.sentTo.map { StoredAddress(it.accountId, it.address) },
                to = filters.to.toList(),
                receivedIn = filters.receivedIn.map { it.name },
                account = filters.account,
                folders = filters.folders.map { StoredFolder(it.loginId, it.mailboxId, it.includeSubfolders) },
                includedBins = filters.includedBins.map { it.name },
                allFolders = filters.allFolders,
                date = StoredDate.of(filters.date),
                size = filters.size.name,
                sort = filters.sort.name,
            )
    }
}

@Serializable
internal data class StoredSender(
    @SerialName("name") val name: String = "",
    @SerialName("addresses") val addresses: List<String> = emptyList(),
)

@Serializable
internal data class StoredAddress(
    @SerialName("login") val login: String,
    @SerialName("address") val address: String,
)

@Serializable
internal data class StoredFolder(
    @SerialName("login") val login: String,
    @SerialName("folder") val folder: String,
    @SerialName("subfolders") val subfolders: Boolean = true,
)

/** A preset by its [name], or the days [from] to [to] as ISO dates. */
@Serializable
internal data class StoredDate(
    @SerialName("name") val name: String? = null,
    @SerialName("from") val from: String? = null,
    @SerialName("to") val to: String? = null,
) {
    fun toFilter(): DateFilter? {
        val start = from?.let(LocalDate.Formats.ISO::parseOrNull)
        val end = to?.let(LocalDate.Formats.ISO::parseOrNull)
        return if (start != null && end != null) DateFilter.Range(start, end) else presets[name]
    }

    companion object {
        private val presets =
            mapOf(
                "today" to DateFilter.Today,
                "last7" to DateFilter.Last7,
                "last30" to DateFilter.Last30,
                "year" to DateFilter.ThisYear,
            )

        fun of(date: DateFilter): StoredDate? =
            when (date) {
                DateFilter.Any -> null
                is DateFilter.Range -> StoredDate(from = date.from.toString(), to = date.to.toString())
                else -> StoredDate(presets.entries.first { it.value == date }.key)
            }
    }
}

/** The constant called [name], or null for one this version does not know. */
internal inline fun <reified T : Enum<T>> enumOf(name: String?): T? = enumValues<T>().firstOrNull { it.name == name }

private inline fun <reified T : Enum<T>> List<String>.enums(): Set<T> = mapNotNull { enumOf<T>(it) }.toSet()
