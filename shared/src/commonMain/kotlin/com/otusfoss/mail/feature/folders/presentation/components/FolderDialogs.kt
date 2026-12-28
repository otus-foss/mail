package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.retain.retain
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.core.designsystem.shared.overlays.components.InputSheet
import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.feature.folders.domain.folderNameProblem
import com.otusfoss.mail.feature.folders.presentation.FolderDialog
import com.otusfoss.mail.feature.folders.presentation.FolderEdit
import com.otusfoss.mail.feature.folders.presentation.message

/**
 * Shows [dialog]. A folder that disappeared after a reload closes it, and so does a missing account
 * once the folders have [settled]: after a rotation they load again while the dialog waits.
 */
@Composable
fun FolderDialogs(
    dialog: FolderDialog,
    account: AccountFolders?,
    actions: FolderActions,
    settled: Boolean = true,
    onDialog: (FolderDialog?) -> Unit,
) {
    val close = { onDialog(null) }
    // Kept here, which shows before the folders load, so a rotation keeps the new folder's color and rules.
    val setup = retain(dialog) { mutableStateOf<NewFolderSetup?>(null) }
    val folder = (dialog as? FolderDialog.Edit)?.let { account?.folder(it.folderId) }
    when {
        account == null -> if (settled) LaunchedEffect(dialog) { close() }
        dialog is FolderDialog.Create -> NewFolderSheet(account, dialog.parentId, actions, setup, close)
        dialog !is FolderDialog.Edit || folder == null -> LaunchedEffect(dialog) { close() }
        else -> FolderChangeDialog(dialog, folder, account, actions, onDialog)
    }
}

@Composable
private fun FolderChangeDialog(
    dialog: FolderDialog.Edit,
    folder: MailFolder,
    account: AccountFolders,
    actions: FolderActions,
    onDialog: (FolderDialog?) -> Unit,
) {
    val close = { onDialog(null) }
    // FolderDialogs handles creation before looking up an existing folder.
    when (dialog.edit) {
        FolderEdit.Rename -> RenameFolder(folder, account, actions, close)
        FolderEdit.Delete -> DeleteFolder(folder, actions, close)
        FolderEdit.Move -> FolderParentSheet(folder, account, { actions.onMove(folder, it) }, close)
        FolderEdit.Color -> ChangeFolderColor(dialog, folder, actions, close)
    }
}

@Composable
private fun RenameFolder(
    folder: MailFolder,
    account: AccountFolders,
    actions: FolderActions,
    onDismiss: () -> Unit,
) {
    InputSheet(
        title = "Rename ${folder.name}",
        label = "Name",
        confirmLabel = "Rename",
        onConfirm = { actions.onRename(folder, it) },
        onDismiss = onDismiss,
        initial = folder.name,
        problem = { folderNameProblem(it, folder.parentId, account, renaming = folder)?.message() },
    )
}

@Composable
private fun DeleteFolder(
    folder: MailFolder,
    actions: FolderActions,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        title = "Delete ${folder.name}?",
        message = "This deletes the folder and any rules that sort mail into it.",
        confirmLabel = "Delete",
        onConfirm = { actions.onDelete(folder) },
        onDismiss = onDismiss,
    )
}

@Composable
private fun ChangeFolderColor(
    dialog: FolderDialog.Edit,
    folder: MailFolder,
    actions: FolderActions,
    onDismiss: () -> Unit,
) {
    val color = actions.color(folder)
    if (color == null) {
        LaunchedEffect(dialog) { onDismiss() }
    } else {
        FolderColorSheet(color.current, color.onPick, onDismiss = onDismiss, parent = color.parent)
    }
}
