package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatRelative
import com.otusfoss.core.dateformat.formatRelativeRange
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_alternate_email
import com.otusfoss.core.designsystem.resources.symbol_calendar_add_on
import com.otusfoss.core.designsystem.resources.symbol_person
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.ChipLabel
import com.otusfoss.core.designsystem.shared.controls.elements.ChipRole
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.core.messages.presentation.label
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import org.jetbrains.compose.resources.DrawableResource

@Composable
fun SearchFilterChip(
    filter: InboxFilter,
    search: InboxSearch,
    context: InboxContext,
    dateFormatter: DateFormatter,
    selection: FilterSelection,
    onClick: () -> Unit,
) {
    if (filter == InboxFilter.People && selection.senders.isNotEmpty()) {
        PeopleFilterChip(selection.senders, onClick)
        return
    }
    val mailboxes =
        if (filter == InboxFilter.Accounts && context.allowsMailboxSelection) {
            MailboxSummary.of(search, context.defaultSearch)
        } else {
            null
        }
    if (filter == InboxFilter.Accounts && selection.accounts.isNotEmpty()) {
        AccountsFilterChip(selection.accounts, mailboxes, onClick)
        return
    }
    val mailboxesChanged = context.allowsMailboxSelection && search.mailboxes != context.defaultSearch.mailboxes
    val selected =
        when (filter) {
            InboxFilter.People -> search.senders.isNotEmpty()
            InboxFilter.Date -> search.dateStart != null
            InboxFilter.Accounts -> search.accounts.isNotEmpty() || mailboxesChanged
        }
    val label = filterLabel(filter, search, selected, dateFormatter, mailToday())
    Chip(
        ChipLabel(label, detail = mailboxes?.label),
        onClick,
        Modifier.mailboxDescription(label, mailboxes),
        selected = selected,
        role = ChipRole.Button,
    ) { Symbol(filterIcon(filter)) }
}

/** Spoken in place of the divider line, such as "All accounts, Inbox, Archive". */
private fun Modifier.mailboxDescription(
    label: String,
    mailboxes: MailboxSummary?,
): Modifier = mailboxes?.let { semantics { contentDescription = "$label, ${it.description}" } } ?: this

private fun filterIcon(filter: InboxFilter): DrawableResource =
    when (filter) {
        InboxFilter.People -> Res.drawable.symbol_person
        InboxFilter.Date -> Res.drawable.symbol_calendar_add_on
        InboxFilter.Accounts -> Res.drawable.symbol_alternate_email
    }

private fun filterLabel(
    filter: InboxFilter,
    search: InboxSearch,
    selected: Boolean,
    dateFormatter: DateFormatter,
    today: LocalDate,
): String =
    when (filter) {
        InboxFilter.People -> if (selected) "From · ${search.senders.size}" else filter.title
        InboxFilter.Date -> dateFilterLabel(search, dateFormatter, today)
        InboxFilter.Accounts -> accountsLabel(search.accounts.size)
    }

private fun accountsLabel(picked: Int): String = if (picked > 0) "Accounts · $picked" else "All accounts"

/** Presets keep short labels; custom dates follow the user's date format. */
internal fun dateFilterLabel(
    search: InboxSearch,
    dateFormatter: DateFormatter,
    today: LocalDate,
): String {
    val start = search.dateStart ?: return InboxFilter.Date.title
    val first = LocalDate.parse(start)
    val last = LocalDate.parse(search.dateEnd ?: start)
    return when {
        first == today.minus(WEEK_RANGE_OFFSET, DateTimeUnit.DAY) && last == today -> "This week"
        first == today.minus(MONTH_RANGE_OFFSET, DateTimeUnit.DAY) && last == today -> "This month"
        first == last -> dateFormatter.formatRelative(first, today)
        else -> dateFormatter.formatRelativeRange(first, last, today, separator = "–")
    }
}

private const val WEEK_RANGE_OFFSET = 6
private const val MONTH_RANGE_OFFSET = 29
