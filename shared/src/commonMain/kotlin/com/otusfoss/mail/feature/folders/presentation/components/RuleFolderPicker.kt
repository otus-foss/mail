package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.elements.DestinationPill
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_bookmark
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetControlInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.shared.selection.components.PickerSearch
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.mailbox.presentation.symbol
import com.otusfoss.mail.core.messages.presentation.components.MoveFolderList
import com.otusfoss.mail.core.messages.presentation.containsSearch
import com.otusfoss.mail.core.messages.presentation.matchesSearch
import com.otusfoss.mail.core.messages.presentation.ownFolders
import com.otusfoss.mail.feature.folders.presentation.RuleFolders

/**
 * The folder a rule files into, picked with one tap as in the Move to sheet: a search, the system
 * folders as pills, and the user's own as a tree. [current] is the folder the rule files into now.
 */
@Composable
internal fun RuleFolderPicker(
    folders: RuleFolders,
    current: String?,
    onPick: (folderId: String) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val system = folders.system.filter { folders.nameOf(it).containsSearch(query) || it.matchesSearch(query) }
    val own = folders.all.ownFolders().filter { it.matchesSearch(query) }
    Column(verticalArrangement = Arrangement.spacedBy(SheetTokens.gap)) {
        PickerSearch(query, { query = it }, "Search folders", Modifier.sheetControlInset())
        if (system.isNotEmpty()) {
            FlowRow(Modifier.sheetControlInset(), horizontalArrangement = Arrangement.spacedBy(Spacing.inlineGap)) {
                system.forEach { folder ->
                    DestinationPill(
                        folders.nameOf(folder),
                        if (folders.isReadLater(folder)) Res.drawable.symbol_bookmark else folder.shortcut.symbol,
                        { onPick(folder.folderId) },
                        // Only the current one is a toggle; the others are buttons that pick and close.
                        selected = true.takeIf { folder.folderId == current },
                    )
                }
            }
        }
        MoveFolderList(own, current, searching = query.isNotBlank(), onMove = { onPick(it.folderId) })
        if (system.isEmpty() && own.isEmpty()) {
            Caption(
                if (query.isBlank()) "No folders yet." else "No folders match.",
                Modifier.sheetInset(),
                heading = false,
            )
        }
    }
}
