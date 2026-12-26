package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add
import com.otusfoss.core.designsystem.resources.symbol_close
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.shared.pages.components.PageNote
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens

/**
 * Adds custom labels and lists the ones in use with how many saved cards use each, including labels
 * only the open contact uses so far. Delete asks first, since it changes every one of those cards;
 * their values keep no label afterwards.
 */
@Composable
internal fun LabelsSheet(
    labels: ContactLabels,
    onNew: () -> Unit,
    onDismiss: () -> Unit,
) {
    var deleting by remember { mutableStateOf<String?>(null) }
    SheetFrame("Labels", onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .sheetRowInset()
                .padding(bottom = SheetTokens.inset),
        ) {
            if (labels.names.isEmpty()) PageNote("No custom labels yet.")
            labels.names.forEach { name ->
                val uses = labels.uses(name)
                SettingRow(
                    name,
                    onClick = null,
                    description =
                        when (uses) {
                            0 -> "Only in this contact, not saved yet"
                            1 -> "On 1 card"
                            else -> "On $uses cards"
                        },
                ) { DeleteLabelButton(name) { deleting = name } }
            }
            SettingRow("New label", onNew, icon = Res.drawable.symbol_add)
        }
    }
    val name = deleting ?: return
    val uses = labels.uses(name)
    ConfirmDialog(
        title = "Delete “$name”?",
        message =
            if (uses == 0) {
                "No saved card uses it."
            } else {
                val cards = if (uses == 1) "1 card" else "$uses cards"
                "It’s removed from $cards. Those addresses and numbers keep no label."
            },
        confirmLabel = "Delete",
        onConfirm = {
            labels.delete(name)
            deleting = null
        },
        onDismiss = { deleting = null },
    )
}

/** The quiet ✕ at a label's end, which asks before it deletes. */
@Composable
private fun DeleteLabelButton(
    name: String,
    onDelete: () -> Unit,
) {
    IconButton("Delete $name", onDelete, look = IconButtonLook.Bare) {
        CompositionLocalProvider(LocalContentColor provides OtusColors.text2) { Symbol(Res.drawable.symbol_close) }
    }
}
