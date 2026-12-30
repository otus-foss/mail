package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.InputSheet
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
    ViewNameSheet("Save view", view.name, onDismiss = { header.overlays.saving = null }) { name ->
        header.closeFilters()
        if (state.searching) header.closeSearch()
        actions.onSave(view.copy(name = name))
    }
}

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
        problem = { typed -> if (typed.isBlank()) "Enter a name." else null },
    )
}
