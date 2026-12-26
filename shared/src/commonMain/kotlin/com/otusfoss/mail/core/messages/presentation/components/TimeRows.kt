package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.components.SheetRow

/**
 * The [rows] of a [TimeSheet], told apart by their labels. A row that goes folds away
 * and one that comes unfolds, so the rows under it slide instead of jumping, as when a date moves
 * under an open sheet. A row that is folding away can no longer be chosen.
 */
@Composable
internal fun TimeRows(
    rows: List<TimeSheetRow>,
    onDismiss: () -> Unit,
) {
    val held = remember { mutableListOf<TimeSheetRow>() }
    // Rows the sheet opens with are there at once; later ones unfold.
    val opening = held.isEmpty()
    val offered = rows.map { it.label }.toSet()
    val all = rows.withThoseGone(held)
    SideEffect {
        held.clear()
        held.addAll(all)
    }
    Column {
        all.forEach { row ->
            key(row.label) {
                var entered by remember { mutableStateOf(opening) }
                LaunchedEffect(Unit) { entered = true }
                val offers = row.label in offered
                val choose = {
                    onDismiss()
                    row.onChoose()
                }
                Collapsible(entered && offers) {
                    SheetRow(row.icon, row.label, choose.takeIf { offers }, value = row.value, checked = row.checked)
                }
            }
        }
    }
}

/**
 * These rows, with each of [before] that they no longer hold still at its old place, so that it
 * has somewhere to fold away. A folded row takes no room.
 */
private fun List<TimeSheetRow>.withThoseGone(before: List<TimeSheetRow>): List<TimeSheetRow> {
    val labels = map { it.label }.toSet()
    return before
        .filter { it.label !in labels }
        .fold(this) { list, gone ->
            val above = before.takeWhile { it.label != gone.label }.map { it.label }
            val at = list.indexOfLast { it.label in above } + 1
            list.take(at) + gone + list.drop(at)
        }
}
