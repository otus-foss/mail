package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.resources.symbol_tune
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputNote
import com.otusfoss.core.designsystem.shared.overlays.components.InputSheet
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetFieldInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.inbox.domain.SavedView
import com.otusfoss.mail.feature.inbox.presentation.InboxContext
import com.otusfoss.mail.feature.inbox.presentation.InboxState
import com.otusfoss.mail.feature.inbox.presentation.ViewActions

/**
 * The filter panel's view actions beside Reset: Save view, which asks for [view]'s name and is
 * greyed out while there is nothing to save, and Edit view on a view's own page.
 */
internal fun ViewActions.barActions(
    view: SavedView?,
    header: InboxHeaderActions,
): List<UiAction> =
    listOfNotNull(
        UiAction("Save view", Res.drawable.symbol_add, enabled = view != null) { header.overlays.saving = view },
        onEditPills?.let { UiAction("Edit pills", Res.drawable.symbol_tune, onClick = it) },
        onEdit?.let { edit ->
            UiAction("Edit view", Res.drawable.symbol_edit) {
                header.closeFilters()
                edit()
            }
        },
    )

/** The sheet that names the view being saved. Saving leaves the panel, and the search the view now holds. */
@Composable
internal fun SaveViewLayer(
    page: InboxContext,
    state: InboxState,
    header: InboxHeaderActions,
) {
    val view = header.overlays.saving ?: return
    val actions = page.views ?: return
    SaveViewSheet(view.name, onDismiss = { header.overlays.saving = null }) { name, pin ->
        header.closeFilters()
        if (state.searching) header.closeSearch()
        actions.onSave(view.copy(name = name), pin)
    }
}

@Composable
private fun SaveViewSheet(
    initial: String,
    onDismiss: () -> Unit,
    onSave: (String, Boolean) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initial) }
    var pin by rememberSaveable { mutableStateOf(false) }
    // As in Core's InputSheet, a field the user has not edited shows no error.
    val error = nameProblem(name).takeIf { name != initial }
    val save =
        UiAction("Save", enabled = nameProblem(name) == null) {
            onSave(name.trim(), pin)
            onDismiss()
        }
    SheetFrame("Save view", onDismiss, done = save) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = SheetTokens.inset)) {
            InputField(
                "Name",
                name,
                { name = it },
                Modifier.sheetFieldInset(),
                note = error?.let { InputNote(it, announced = true) },
                startsFocused = true,
            )
            SettingToggleRow("Pin to Inbox", pin, { pin = it }, Modifier.sheetRowInset())
        }
    }
}

private fun nameProblem(name: String): String? = if (name.isBlank()) "Enter a name." else null

/** Asks for a view's name, starting with [name]. Two views can share one. */
@Composable
internal fun ViewNameSheet(
    title: String,
    name: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    InputSheet(
        title,
        "Name",
        "Save",
        onConfirm = { onSave(it.trim()) },
        onDismiss = onDismiss,
        initial = name,
        problem = ::nameProblem,
    )
}
