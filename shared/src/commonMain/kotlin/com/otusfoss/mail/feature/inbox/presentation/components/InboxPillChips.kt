package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.CountBadge
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.presentation.icon
import com.otusfoss.mail.core.messages.presentation.label
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.presentation.FolderPillOption
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.core.settings.presentation.icon
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.ViewActions

/**
 * The selected view leads the row, followed by active filters and the remaining pills in the
 * user's order. Pressing the selected view again returns to the Inbox. Unread
 * shows [unreadCount] in place of its icon while there is unread mail, on or off.
 */
@Composable
internal fun ContextPanelScope.InboxRowPills(
    context: InboxContext,
    filters: ActiveFilters,
    onFolder: (InboxPill.FolderPill?) -> Unit,
    unreadCount: Int = 0,
) {
    val pills = context.pills
    val selected = context.views?.selected?.takeIf { it in pills.pills }
    if (selected != null) ViewPill(pills, selected, context.views)
    val unreadBadge = unreadCount.takeIf { it > 0 }?.badgeText()
    filters.active.forEach { facet ->
        item(facet.key) {
            val onClick = facet.tap
            val count = unreadBadge.takeIf { facet.key == ReadStatus.Unread }
            if (count != null) {
                Chip(ReadStatus.Unread.label, onClick, selected = true) { CountBadge(count) }
            } else {
                facet.pill(onClick)
            }
        }
    }
    pills.pills.forEach { pill ->
        when (pill) {
            is InboxPill.Filter -> FilterPill(pill, filters, unreadBadge)
            is InboxPill.FolderPill -> FolderPill(pills, pill, context.folderPill?.pill, onFolder)
            is InboxPill.View -> if (pill != selected) ViewPill(pills, pill, context.views)
        }
    }
}

@Composable
private fun ContextPanelScope.ViewPill(
    pills: InboxPills,
    pill: InboxPill.View,
    actions: ViewActions?,
) {
    val name = pills.views[pill] ?: return
    if (actions == null) return
    item(pill) {
        Chip(name, { actions.onSelect(pill) }, selected = pill == actions.selected) { Symbol(pill.icon) }
    }
}

@Composable
private fun ContextPanelScope.FilterPill(
    pill: InboxPill.Filter,
    filters: ActiveFilters,
    unreadBadge: String?,
) {
    if (filters.applied.has(pill)) return
    item(pill) {
        val count = unreadBadge.takeIf { pill == InboxPill.Filter.Unread }
        Chip(pill.label, { filters.onChange(filters.applied.with(pill, on = true)) }) {
            if (count != null) CountBadge(count) else Symbol(pill.icon)
        }
    }
}

@Composable
private fun ContextPanelScope.FolderPill(
    pills: InboxPills,
    pill: InboxPill.FolderPill,
    selected: InboxPill.FolderPill?,
    onFolder: (InboxPill.FolderPill?) -> Unit,
) {
    val option = pills.option(pill) ?: return
    item(pill) { FolderPillChip(option, selected = pill == selected, onFolder) }
}

@Composable
internal fun FolderPillChip(
    option: FolderPillOption,
    selected: Boolean,
    onFolder: (InboxPill.FolderPill?) -> Unit,
) {
    Chip(option.label, { onFolder(option.pill.takeUnless { selected }) }, selected = selected) {
        Symbol(option.icon)
    }
}

/** Counts above 99 read "99+", so the badge stays small. */
private fun Int.badgeText(): String = if (this > MAX_BADGE) "$MAX_BADGE+" else toString()

private const val MAX_BADGE = 99
