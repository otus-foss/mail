package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.presentation.label

/** The actions the Rules page offers; each needs [needs] filled before it can be added. */
internal enum class ActionKind(
    val label: String,
    val needs: ActionInput,
) {
    FileInto("File into", ActionInput.Folder),
    AlsoFile("Also file into", ActionInput.Folder),
    MarkRead("Mark read", ActionInput.Nothing),
    Flag("Flag", ActionInput.Nothing),
    Label("Label", ActionInput.Text),
    Forward("Forward", ActionInput.Text),
    Spam("Spam", ActionInput.Nothing),
    Notify("Notify", ActionInput.Level),
}

internal enum class ActionInput { Nothing, Folder, Text, Level }

/** Picks or edits one action. [onDelete] is null for a new action. */
@Composable
internal fun ActionSheet(
    start: RuleAction?,
    folders: List<FolderChoice>,
    onSave: (RuleAction) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var kind by remember { mutableStateOf(start?.kind ?: ActionKind.FileInto) }
    var folderId by remember { mutableStateOf(start?.folderId) }
    var text by remember { mutableStateOf(start?.text.orEmpty()) }
    var level by remember { mutableStateOf((start as? RuleAction.Notify)?.level ?: NotifyLevel.Quiet) }
    val action = action(kind, folderId, text.trim(), level)
    SheetFrame(
        if (start == null) "Add action" else "Action",
        onDismiss,
        done = UiAction(if (start == null) "Add" else "Save", enabled = action != null) { action?.let(onSave) },
        leadingAction =
            onDelete?.let { delete ->
                { done -> SheetHeaderAction("Remove", { delete().also { done() } }) }
            },
    ) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            ChipRow(ActionKind.entries, kind, { it.label }) { kind = it }
            when (kind.needs) {
                ActionInput.Folder -> {
                    ChipRow(folders, folders.firstOrNull { it.id == folderId }, { it.path }) { folderId = it.id }
                }

                ActionInput.Level -> {
                    ChipRow(NotifyLevel.entries, level, { it.label }) { level = it }
                }

                ActionInput.Text -> {
                    InputField(
                        if (kind == ActionKind.Label) "Label" else "Address",
                        text,
                        { text = it },
                        placeholder = if (kind == ActionKind.Label) "ci" else "me@example.org",
                        kind = if (kind == ActionKind.Forward) InputKind.Email else InputKind.Text,
                    )
                }

                ActionInput.Nothing -> {
                    Unit
                }
            }
        }
    }
}

private fun action(
    kind: ActionKind,
    folderId: String?,
    text: String,
    level: NotifyLevel,
): RuleAction? =
    when (kind) {
        ActionKind.FileInto -> folderId?.let { RuleAction.FileInto(it) }
        ActionKind.AlsoFile -> folderId?.let { RuleAction.AlsoFile(it) }
        ActionKind.MarkRead -> RuleAction.MarkRead
        ActionKind.Flag -> RuleAction.Flag
        ActionKind.Label -> text.ifEmpty { null }?.let { RuleAction.Label(it) }
        ActionKind.Forward -> text.takeIf { '@' in it }?.let { RuleAction.Forward(it) }
        ActionKind.Spam -> RuleAction.Spam
        ActionKind.Notify -> RuleAction.Notify(level)
    }

private val RuleAction.kind: ActionKind?
    get() =
        when (this) {
            is RuleAction.FileInto -> ActionKind.FileInto
            is RuleAction.AlsoFile -> ActionKind.AlsoFile
            RuleAction.MarkRead -> ActionKind.MarkRead
            RuleAction.Flag -> ActionKind.Flag
            is RuleAction.Label -> ActionKind.Label
            is RuleAction.Forward -> ActionKind.Forward
            RuleAction.Spam -> ActionKind.Spam
            is RuleAction.Notify -> ActionKind.Notify
            else -> null
        }

private val RuleAction.folderId: String?
    get() = (this as? RuleAction.FileInto)?.folderId ?: (this as? RuleAction.AlsoFile)?.folderId

private val RuleAction.text: String?
    get() = (this as? RuleAction.Label)?.keyword ?: (this as? RuleAction.Forward)?.address
