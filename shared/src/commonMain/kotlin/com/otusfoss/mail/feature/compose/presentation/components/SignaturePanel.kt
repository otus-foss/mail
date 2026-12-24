package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.otusfoss.core.designsystem.mail.compose.elements.AddressPill
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_add_photo_alternate
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.shared.controls.elements.IconButton
import com.otusfoss.core.designsystem.shared.controls.elements.IconButtonLook
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.panels.components.ChipPlacement
import com.otusfoss.core.designsystem.shared.panels.components.ContextPanel
import com.otusfoss.core.designsystem.shared.panels.elements.PanelNavigation
import com.otusfoss.core.designsystem.shared.panels.elements.PanelTitle
import com.otusfoss.core.designsystem.shared.people.components.PersonAvatar
import com.otusfoss.core.designsystem.theme.tokens.layout.PanelTokens
import com.otusfoss.core.designsystem.theme.tokens.people.SenderTokens
import com.otusfoss.mail.core.messages.presentation.components.chipAvatar
import com.otusfoss.mail.feature.compose.presentation.SignatureEditorState
import com.otusfoss.mail.feature.compose.presentation.SignaturesState
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.DrawableResource

/**
 * The signature page's panel: Back, "Signature", and what can be done with it, over the address
 * pill, which switches to another address in place. Add image shows only where the platform can pick
 * images.
 */
@Composable
internal fun SignaturePanel(
    signatures: SignaturesState,
    editor: SignatureEditorState,
    onBack: () -> Unit,
    onCopy: () -> Unit,
    onRemove: () -> Unit,
) {
    ContextPanel(
        placement = ChipPlacement.Overlapping,
        navigation = { PanelNavigation("Back", onBack) },
        chips = {
            fittedRow {
                item(ADDRESS) { AddressChoice(signatures, editor, Modifier.weight(1f, fill = false)) }
            }
        },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PanelTitle("Signature", Modifier.weight(1f).padding(start = PanelTokens.titleStart))
            HeaderButton("Copy signature", Res.drawable.symbol_content_copy, onCopy)
            if (signatures.images != null) AddImageButton(signatures, editor)
            HeaderButton("Remove signature", Res.drawable.symbol_delete, onRemove)
        }
    }
}

@Composable
private fun AddImageButton(
    signatures: SignaturesState,
    editor: SignatureEditorState,
) {
    val scope = rememberCoroutineScope()
    HeaderButton("Add image", Res.drawable.symbol_add_photo_alternate) {
        scope.launch { signatures.pickImage()?.let(editor::addImage) }
    }
}

@Composable
private fun HeaderButton(
    label: String,
    icon: DrawableResource,
    onClick: () -> Unit,
) {
    IconButton(label, onClick, look = IconButtonLook.Bare) { Symbol(icon) }
}

@Composable
private fun AddressChoice(
    signatures: SignaturesState,
    editor: SignatureEditorState,
    modifier: Modifier,
) {
    val sender = editor.identity.sender
    var choosing by remember { mutableStateOf(false) }
    Box(modifier) {
        AddressPill(
            sender.address,
            "Signature of ${sender.address}. Change",
            { choosing = true },
            labelMaxWidth = Dp.Infinity,
        ) { PersonAvatar(sender.chipAvatar, SenderTokens.avatarSize) }
        if (choosing) {
            FromDropdown(
                signatures.identities,
                signatures.accountList,
                recent = emptyList(),
                selected = sender,
                onSelect = editor::switchTo,
                onDismiss = { choosing = false },
            )
        }
    }
}

private const val ADDRESS = "address"
