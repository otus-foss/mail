package com.otusfoss.mail.feature.inbox.presentation.screens

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_check
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBar
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.BarAction
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.filters.components.FilterValueRow
import com.otusfoss.core.designsystem.shared.input.elements.isKeyboardUp
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.core.designsystem.theme.tokens.selection.FilterTokens
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.presentation.FilterOptions
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.components.FilterSections
import com.otusfoss.mail.feature.inbox.presentation.components.PeopleSearches
import com.otusfoss.mail.feature.inbox.presentation.components.ViewNameSheet
import com.otusfoss.mail.feature.inbox.presentation.components.rememberFilterPeople

/**
 * Edits the saved [view]: its name, and in [filters] the choices and order the filter panel offers.
 * Nothing changes until Save, which needs something that narrows the list; leaving drops the edits.
 * Delete asks first.
 */
@Composable
fun ViewEditorScreen(
    view: SavedView,
    filters: InboxFilterState,
    options: FilterOptions,
    dateFormatter: DateFormatter,
    onSave: (SavedView) -> Unit,
    onDelete: () -> Unit,
    onBack: () -> Unit,
) {
    var name by remember { mutableStateOf(view.name) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val edited = view.copy(name = name, filters = filters.applied)
    ActionBarHost(
        // Like the contact editor's, the bar gives way to the keyboard, so it covers no field.
        bar = if (isKeyboardUp()) null else ({ SaveBar(edited.narrows) { onSave(edited) } }),
        Modifier.fillMaxSize(),
    ) { barPadding ->
        Subpage("Edit view", onBack) {
            FilterValueRow(
                Res.drawable.symbol_edit,
                "Name",
                name,
                { renaming = true },
                Modifier.padding(horizontal = PageTokens.textInset),
            )
            FilterSections(
                filters.applied,
                options,
                dateFormatter,
                onEdit = { change -> filters.update(change(filters.applied)) },
                PeopleSearches(
                    filters.senders,
                    filters.recipients,
                    rememberFilterPeople(filters, options, messages = emptyList()),
                ),
                // The page insets its body already, but not up to its text.
                inset = PageTokens.textInset,
            )
            Spacer(Modifier.height(FilterTokens.sectionGap))
            SettingRow("Delete view", { deleting = true }, icon = Res.drawable.symbol_delete)
            BarSpace(barPadding)
        }
    }
    if (renaming) ViewNameSheet("Rename view", name, onDismiss = { renaming = false }) { name = it }
    if (deleting) {
        ConfirmDialog(
            "Delete ${view.name}?",
            "The view leaves the sidebar. Your mail stays where it is.",
            "Delete",
            onConfirm = onDelete,
            onDismiss = { deleting = false },
        )
    }
}

@Composable
private fun SaveBar(
    enabled: Boolean,
    onSave: () -> Unit,
) = ActionBar(BarAction(UiAction("Save", Res.drawable.symbol_check, enabled = enabled, onClick = onSave)))

/** Lets the last row scroll clear of the bar. */
@Composable
private fun BarSpace(barPadding: PaddingValues) = Spacer(Modifier.padding(barPadding))
