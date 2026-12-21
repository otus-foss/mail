package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_palette_add
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceAction
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.theme.colors.FolderColor

/**
 * Picks a folder's icon color, [current] being the stored name. Default comes first, apart from
 * the colors. Each color's palette button opens its steps under it, in a group with it, so a
 * subfolder can take a step of its parent's color; the [parent] folder's color says so on its row.
 * A choice applies at once: [onPick] gets null for Default, else the color's name.
 */
@Composable
internal fun FolderColorSheet(
    current: String?,
    onPick: (String?) -> Unit,
    onDismiss: () -> Unit,
    parent: String? = null,
) {
    val selected = FolderColor.named(current)
    val parentColor = FolderColor.named(parent).takeUnless { it == FolderColor.Default }
    // A picked step, and the parent's, show their color open so the row is on screen.
    var open by remember {
        mutableStateOf(listOfNotNull(selected, parentColor).filter { it.step > 0 }.map { it.root }.toSet())
    }
    val shown = FolderColor.entries.flatMap { color -> listOf(color) + if (color in open) color.steps else emptyList() }
    ChoiceSheet(
        "Color",
        ChoiceOptions(
            shown,
            selected,
            default = FolderColor.Default,
            // An open color and its steps sit in a group of their own.
            bundle = { color -> color.root.takeIf { it in open } },
        ),
        // The swatch is decoration; screen readers hear only the color's name.
        row = { color ->
            ChoiceRow(
                color.label,
                detail = "Parent folder".takeIf { color == parentColor },
                swatch = color,
                // Each step sits one level further in, so the steps climb away from their color.
                indent = color.step.toFloat(),
                action =
                    color.takeIf { it.step == 0 && it.steps.isNotEmpty() }?.let {
                        ChoiceAction(
                            Res.drawable.symbol_palette_add,
                            (if (it in open) "Hide steps of " else "Show steps of ") + it.label,
                            on = it in open,
                        ) { open = if (it in open) open - it else open + it }
                    },
            )
        },
        onSelect = { onPick(it.takeUnless { color -> color == FolderColor.Default }?.name) },
        onDismiss = onDismiss,
    )
}
