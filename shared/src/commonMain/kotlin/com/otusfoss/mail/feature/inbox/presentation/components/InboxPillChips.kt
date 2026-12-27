package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.ChipRole
import com.otusfoss.core.designsystem.shared.controls.elements.CountBadge
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanelScope
import com.otusfoss.core.designsystem.shared.panels.components.expansionReturnPoint
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.categories.presentation.icon
import com.otusfoss.mail.core.categories.presentation.label
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.presentation.icon
import com.otusfoss.mail.core.messages.presentation.label
import com.otusfoss.mail.core.settings.domain.InboxPill
import com.otusfoss.mail.core.settings.presentation.FolderPillOption
import com.otusfoss.mail.core.settings.presentation.InboxPills
import com.otusfoss.mail.core.settings.presentation.icon
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.inbox.presentation.CategoryTabs

/**
 * The row outside search: the [categories] pills first, while they are on, then the page's active
 * filters, drawn as the search pills are; pressing
 * an on/off one removes it, and pressing one with choices opens its filter page. Then the user's
 * pills in their order. A filter pill turns its filter on, which moves it to the front; a folder
 * pill shows its folders' mail, and pressing it again returns to the page's own. The Unread pill
 * shows [unreadCount] in a circle in place of its icon while there is unread mail, on or off.
 */
@Composable
internal fun ContextPanelScope.InboxRowPills(
    pills: InboxPills,
    filters: ActiveFilters,
    folderPill: InboxPill.FolderPill?,
    onFolder: (InboxPill.FolderPill?) -> Unit,
    unreadCount: Int = 0,
    categories: CategoryTabs? = null,
) {
    if (categories != null) CategoryPills(categories)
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
            is InboxPill.FolderPill -> FolderPill(pills, pill, folderPill, onFolder)
        }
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
        val onClick = { filters.onChange(filters.applied.with(pill, on = true)) }
        Chip(pill.label, onClick, Modifier.expansionReturnPoint()) {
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
    val onClick = { onFolder(option.pill.takeUnless { selected }) }
    Chip(option.label, onClick, Modifier.expansionReturnPoint(), selected = selected) {
        Symbol(option.icon)
    }
}

/**
 * One pill per shown category, Primary first, the selected one on. A pill with unread mail shows
 * the count in place of its icon.
 */
@Composable
private fun ContextPanelScope.CategoryPills(tabs: CategoryTabs) {
    tabs.settings.tabs.forEach { category ->
        item(category) {
            val count = tabs.unread[category]?.takeIf { it > 0 }?.badgeText()
            // One category is always on, so screen readers hear a radio button, not a checkbox.
            Chip(
                category.label,
                { tabs.press(category) },
                Modifier.expansionReturnPoint(),
                selected = category == tabs.selected,
                role = ChipRole.Radio,
            ) {
                if (count != null) CountBadge(count) else Symbol(category.icon)
            }
        }
    }
}

/** Counts above 99 read "99+", so the badge stays small. */
private fun Int.badgeText(): String = if (this > MAX_BADGE) "$MAX_BADGE+" else toString()

private const val MAX_BADGE = 99
