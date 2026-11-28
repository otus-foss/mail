package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_edit
import com.otusfoss.core.designsystem.shared.overlays.components.InputSheet
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.core.designsystem.shared.settings.elements.ValueButton
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.feature.compose.presentation.name

/**
 * A Name row for each of one account's [identities], which opens a sheet that changes it through
 * [onSave]. Only when the account has several does each row name its address.
 */
@Composable
internal fun SenderNameRows(
    identities: List<SendIdentity>,
    onSave: (SendIdentity, String) -> Unit,
) {
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    identities.forEach { identity ->
        SettingRow(
            SENDER_NAME_ROW,
            { editing = identity.id },
            description = identity.sender.address.takeIf { identities.size > 1 },
            icon = Res.drawable.symbol_edit,
        ) { ValueButton(identity.name.ifEmpty { "Add" }) }
    }
    identities.firstOrNull { it.id == editing }?.let { identity ->
        InputSheet(
            title = "Sender name",
            label = SENDER_NAME_ROW,
            confirmLabel = "Save",
            onConfirm = { onSave(identity, it) },
            onDismiss = { editing = null },
            initial = identity.name,
        )
    }
}

/** The title of each Name row, which settings search also shows. */
internal const val SENDER_NAME_ROW = "Name"
