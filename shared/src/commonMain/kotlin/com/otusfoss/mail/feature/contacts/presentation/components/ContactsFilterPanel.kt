package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_contacts
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.ChipLook
import com.otusfoss.core.designsystem.shared.controls.elements.ChipRole
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.filters.components.FilterSection
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.panels.components.PanelSheet
import com.otusfoss.core.designsystem.shared.panels.components.PanelSheetHeader
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.theme.tokens.selection.FilterTokens
import com.otusfoss.mail.feature.contacts.presentation.icon
import com.otusfoss.mail.feature.contacts.presentation.owner
import org.jetbrains.compose.resources.DrawableResource

/**
 * Which address books the list shows, any number of them, in the Contacts panel unfolded from
 * [collapsedHeight] tall to no further than the page's bar, [barHeight] from the bottom. Books are
 * grouped by whose they are, so a long list stays readable, and the page's [search] stays in reach
 * above them. A choice applies at once; back, the chevron, a tap outside, or a swipe up closes the
 * panel.
 */
@Composable
internal fun ContactsFilterPanel(
    open: Boolean,
    filter: BookFilter,
    collapsedHeight: Dp,
    barHeight: Dp,
    onDismiss: () -> Unit,
    search: @Composable () -> Unit,
) {
    PanelSheet(
        open,
        collapsedHeight,
        onDismiss,
        header = {
            PanelSheetHeader(
                navigation = { PanelNavigation("Close filters", onDismiss) },
                modifier = Modifier.semantics { paneTitle = "Address books" },
                content = search,
            )
        },
        Modifier.padding(bottom = barHeight.coerceAtLeast(FilterTokens.screenInset)),
    ) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).sheetInset(),
            verticalArrangement = Arrangement.spacedBy(FilterTokens.sectionGap),
        ) {
            BookChip("All contacts", Res.drawable.symbol_contacts, filter.chosen.isEmpty(), ChipRole.Radio) {
                filter.onChange(emptySet())
            }
            filter.books.groupBy { it.owner() }.forEach { (owner, owned) ->
                FilterSection(owner) {
                    owned.forEach { book ->
                        BookChip(book.name, book.icon, book.key in filter.chosen) {
                            filter.onChange(filter.chosen.toggled(book.key))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BookChip(
    name: String,
    icon: DrawableResource,
    selected: Boolean,
    role: ChipRole = ChipRole.Checkbox,
    onClick: () -> Unit,
) {
    Chip(name, onClick, selected = selected, role = role, look = ChipLook.Quiet) { Symbol(icon) }
}
