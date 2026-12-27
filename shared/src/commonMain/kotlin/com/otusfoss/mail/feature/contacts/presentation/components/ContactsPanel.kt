package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_close
import com.otusfoss.core.designsystem.resources.symbol_contacts
import com.otusfoss.core.designsystem.resources.symbol_filter_list
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.ChipLook
import com.otusfoss.core.designsystem.shared.controls.elements.ChipRole
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.input.elements.SearchField
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigationIcon
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.mail.feature.contacts.presentation.icon

/**
 * The Contacts header: a search field, or the number selected while a selection is on. Once there
 * is more than one book, pills across the panel's edge pick any number of them. The filter button at
 * their end lists every book by account, as the inbox's pills end in its filters.
 */
@Composable
internal fun ContactsPanel(
    query: String,
    onQueryChange: (String) -> Unit,
    filter: BookFilter,
    selected: Int,
    onOpenNavigation: () -> Unit,
    onClearSelection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val books = filter.books
    val chosen = filter.chosen
    ContextPanel(
        modifier,
        placement = if (books.size > 1) ChipPlacement.Overlapping else ChipPlacement.None,
        navigation = { ContactsNavigation(selected, onOpenNavigation, onClearSelection) },
        trailingAction = {
            if (books.size > 1 && selected == 0) {
                IconButton(
                    if (chosen.isEmpty()) "Open filters" else "Open filters, ${chosen.size} active",
                    filter.onOpenFilters,
                    badgeCount = chosen.size,
                ) { Symbol(Res.drawable.symbol_filter_list) }
            }
        },
        chips = {
            if (books.size > 1) {
                item("all") {
                    Chip(
                        "All",
                        { filter.onChange(emptySet()) },
                        selected = chosen.isEmpty(),
                        role = ChipRole.Radio,
                        look = ChipLook.Quiet,
                    ) { Symbol(Res.drawable.symbol_contacts) }
                }
                books.forEach { shown ->
                    item(shown.key) {
                        Chip(
                            shown.name,
                            { filter.onChange(chosen.toggled(shown.key)) },
                            selected = shown.key in chosen,
                            look = ChipLook.Quiet,
                        ) { Symbol(shown.icon) }
                    }
                }
            }
        },
    ) {
        if (selected > 0) {
            PanelTitle("$selected selected", Modifier.padding(start = PanelTokens.titleStart))
        } else {
            ContactsSearch(query, onQueryChange)
        }
    }
}

/** The header's leading button: clear the selection while one is on, or else open navigation. */
@Composable
private fun ContactsNavigation(
    selected: Int,
    onOpenNavigation: () -> Unit,
    onClearSelection: () -> Unit,
) {
    if (selected > 0) {
        PanelNavigation("Clear selection", onClearSelection, icon = PanelNavigationIcon.Close)
    } else {
        PanelNavigation("Open navigation", onOpenNavigation)
    }
}

/** The search field, with a button that clears it once it holds text. */
@Composable
internal fun ContactsSearch(
    query: String,
    onQueryChange: (String) -> Unit,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SearchField(query, onQueryChange, "Search contacts", Modifier.weight(1f))
        if (query.isNotEmpty()) {
            IconButton("Clear search", { onQueryChange("") }, look = IconButtonLook.Bare) {
                Symbol(Res.drawable.symbol_close)
            }
        }
    }
}

/** This set with [key] added, or removed when it was in. */
internal fun <T> Set<T>.toggled(key: T): Set<T> = if (key in this) this - key else this + key
