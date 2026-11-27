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
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_bolt
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_drive_file_move
import com.otusfoss.core.designsystem.resources.symbol_flag
import com.otusfoss.core.designsystem.resources.symbol_forward
import com.otusfoss.core.designsystem.resources.symbol_label
import com.otusfoss.core.designsystem.resources.symbol_mark_email_read
import com.otusfoss.core.designsystem.resources.symbol_nightlight
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_notifications_off
import com.otusfoss.core.designsystem.resources.symbol_report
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
import org.jetbrains.compose.resources.DrawableResource

/** The actions the Rules page offers, with icon and help; each needs [needs] filled before it can be added. */
internal enum class ActionKind(
    val label: String,
    val needs: ActionInput,
    val icon: DrawableResource,
    val help: String,
) {
    FileInto(
        "File into",
        ActionInput.Folder,
        Res.drawable.symbol_drive_file_move,
        "Moves the mail into a folder. The first filing rule that matches wins.",
    ),
    AlsoFile(
        "Also file into",
        ActionInput.Folder,
        Res.drawable.symbol_content_copy,
        "Puts the mail in a folder too and keeps it in the inbox.",
    ),
    MarkRead(
        "Mark read",
        ActionInput.Nothing,
        Res.drawable.symbol_mark_email_read,
        "Marks the mail as read when it arrives.",
    ),
    Flag("Flag", ActionInput.Nothing, Res.drawable.symbol_flag, "Flags the mail when it arrives."),
    Label(
        "Label",
        ActionInput.Text,
        Res.drawable.symbol_label,
        "Adds a keyword that other mail apps may show as a tag. One word, no spaces.",
    ),
    Forward(
        "Forward",
        ActionInput.Text,
        Res.drawable.symbol_forward,
        "Sends a copy to another address and keeps the mail.",
    ),
    Spam(
        "Spam",
        ActionInput.Nothing,
        Res.drawable.symbol_report,
        "Moves the mail to Spam, which also teaches the server's spam filter.",
    ),
    Notify(
        "Notify",
        ActionInput.Level,
        Res.drawable.symbol_notifications,
        "How this phone alerts for the mail: as usual, quietly without sound, never, or with priority. " +
            "It runs on this phone, so it can't share a rule with mail actions.",
    ),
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
            ChipRow(ActionKind.entries, kind, { it.label }, { chipSymbol(it.icon) }) { kind = it }
            HelpLine(kind.label, listOf(kind.help))
            when (kind.needs) {
                ActionInput.Folder -> {
                    ChipRow(folders, folders.firstOrNull { it.id == folderId }, { it.path }, { folderGlyph(it) }) {
                        folderId =
                            it.id
                    }
                }

                ActionInput.Level -> {
                    ChipRow(NotifyLevel.entries, level, { it.label }, { chipSymbol(it.icon) }) { level = it }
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

                ActionInput.Nothing -> {}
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

private val NotifyLevel.icon: DrawableResource
    get() =
        when (this) {
            NotifyLevel.Normal -> Res.drawable.symbol_notifications
            NotifyLevel.Quiet -> Res.drawable.symbol_nightlight
            NotifyLevel.Off -> Res.drawable.symbol_notifications_off
            NotifyLevel.Priority -> Res.drawable.symbol_bolt
        }
