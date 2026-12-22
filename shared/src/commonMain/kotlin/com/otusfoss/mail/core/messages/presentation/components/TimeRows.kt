package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.rows.components.Collapsible
import com.otusfoss.core.designsystem.shared.rows.components.GroupRow
import com.otusfoss.core.designsystem.shared.rows.components.RowGroup
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes

/**
 * The [rows] of one card of a [TimeSheet], told apart by their labels. A row that goes folds away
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
    val firstStaying = all.indexOfFirst { it.label in offered }
    RowGroup(
        listOf {
            Column {
                all.forEachIndexed { index, row ->
                    key(row.label) {
                        var entered by remember { mutableStateOf(opening) }
                        LaunchedEffect(Unit) { entered = true }
                        val offers = row.label in offered
                        val choose = {
                            onDismiss()
                            row.onChoose()
                        }
                        Collapsible(entered && offers) {
                            // Each row takes one line along: above it, or below it for a row that
                            // leaves from the top, so no line is left over or jumps.
                            Column {
                                if (index > firstStaying) RowLine()
                                GroupRow(
                                    row.icon,
                                    row.label,
                                    choose.takeIf { offers },
                                    value = row.value,
                                    checked = row.checked,
                                )
                                if (index < firstStaying) RowLine()
                            }
                        }
                    }
                }
            }
        },
    )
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

/** The line a [RowGroup] puts between two rows, drawn by the row here so that it folds with it. */
@Composable
private fun RowLine() {
    Box(Modifier.fillMaxWidth().height(Sizes.borderWidth).background(OtusColors.bgLight))
}
