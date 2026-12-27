package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_content_copy
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_drive_file_move
import com.otusfoss.core.designsystem.resources.symbol_flag
import com.otusfoss.core.designsystem.resources.symbol_forward
import com.otusfoss.core.designsystem.resources.symbol_label
import com.otusfoss.core.designsystem.resources.symbol_mark_email_read
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.presentation.RuleFolders
import org.jetbrains.compose.resources.DrawableResource

/** The actions the Rules page offers, with icon and help; each needs [needs] filled before it can be added. */
enum class ActionKind(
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
}

enum class ActionInput { Nothing, Folder, Text }

/** What the sheet of one action holds before Add or Save: the picked [kind] and the typed [text]. */
data class ActionForm(
    val kind: ActionKind,
    val text: String,
) {
    companion object {
        /** The form of [action], or of a new one. */
        fun of(action: RuleAction?): ActionForm =
            ActionForm(action?.kind ?: ActionKind.FileInto, action?.text.orEmpty())
    }
}

/**
 * Picks or edits one action, keeping what the user picks in [form] through [onForm]. A folder,
 * Mark read, or Flag saves with its tap; a label or an address is typed, so it has a done action.
 * [onDelete] is null for a new action.
 */
@Composable
internal fun ActionSheet(
    start: RuleAction?,
    form: ActionForm,
    onForm: (ActionForm) -> Unit,
    folders: RuleFolders,
    onSave: (RuleAction) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val (kind, text) = form
    val typed = kind.typed(text.trim())
    SheetFrame(
        if (start == null) "Add action" else "Action",
        onDismiss,
        done =
            UiAction(if (start == null) "Add" else "Save", enabled = typed != null) { typed?.let(onSave) }
                .takeIf { kind.needs == ActionInput.Text },
        leadingAction =
            onDelete?.let { delete ->
                { SheetHeaderAction("Remove", delete, icon = Res.drawable.symbol_delete) }
            },
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = SheetTokens.inset),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            Column(Modifier.sheetInset(), verticalArrangement = Arrangement.spacedBy(SheetTokens.gap)) {
                ChipRow(ActionKind.entries, kind, { it.label }, { chipSymbol(it.icon) }) {
                    onForm(form.copy(kind = it))
                    it.instant?.let(onSave)
                }
                HelpLine(kind.label, listOf(kind.help), kind.examples)
                if (kind.needs == ActionInput.Text) {
                    InputField(
                        if (kind == ActionKind.Label) "Label" else "Address",
                        text,
                        { onForm(form.copy(text = it)) },
                        placeholder = if (kind == ActionKind.Label) "ci" else "me@example.org",
                        kind = if (kind == ActionKind.Forward) InputKind.Email else InputKind.Text,
                    )
                }
            }
            if (kind.needs == ActionInput.Folder) {
                RuleFolderPicker(folders, start?.folderId?.takeIf { start.kind == kind }) { onSave(kind.filing(it)) }
            }
        }
    }
}

/** The action this kind makes on its own; null when it still needs a folder or text. */
private val ActionKind.instant: RuleAction?
    get() =
        when (this) {
            ActionKind.MarkRead -> RuleAction.MarkRead
            ActionKind.Flag -> RuleAction.Flag
            else -> null
        }

private fun ActionKind.filing(folderId: String): RuleAction =
    if (this == ActionKind.AlsoFile) RuleAction.AlsoFile(folderId) else RuleAction.FileInto(folderId)

/** The action [text] makes for a kind that needs it; null while it is incomplete. */
private fun ActionKind.typed(text: String): RuleAction? =
    when (this) {
        ActionKind.Label -> text.ifEmpty { null }?.let { RuleAction.Label(it) }
        ActionKind.Forward -> text.takeIf { '@' in it }?.let { RuleAction.Forward(it) }
        else -> null
    }

/** The editor's kind for this action, or null for one the editor cannot add. */
internal val RuleAction.kind: ActionKind?
    get() =
        when (this) {
            is RuleAction.FileInto -> ActionKind.FileInto
            is RuleAction.AlsoFile -> ActionKind.AlsoFile
            RuleAction.MarkRead -> ActionKind.MarkRead
            RuleAction.Flag -> ActionKind.Flag
            is RuleAction.Label -> ActionKind.Label
            is RuleAction.Forward -> ActionKind.Forward
            else -> null
        }

private val RuleAction.folderId: String?
    get() = (this as? RuleAction.FileInto)?.folderId ?: (this as? RuleAction.AlsoFile)?.folderId

private val RuleAction.text: String?
    get() = (this as? RuleAction.Label)?.keyword ?: (this as? RuleAction.Forward)?.address
