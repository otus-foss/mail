package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clipToBounds
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_expand_less
import com.otusfoss.core.designsystem.resources.symbol_expand_more
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoText
import com.otusfoss.core.designsystem.shared.feedback.components.InfoTip
import com.otusfoss.core.designsystem.shared.folders.elements.FolderGlyph
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.input.elements.InputNote
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.controls.ControlTokens
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.presentation.ConditionForm
import com.otusfoss.mail.feature.folders.presentation.ConditionKind
import com.otusfoss.mail.feature.folders.presentation.help
import com.otusfoss.mail.feature.folders.presentation.icon
import com.otusfoss.mail.feature.folders.presentation.label
import org.jetbrains.compose.resources.DrawableResource

/** A folder a condition or action can name: its id and the path the user sees. */
data class FolderChoice(
    val id: String,
    val path: String,
    val icon: DrawableResource,
    /** The folder's color name, as the user set it; null for none or while colors are hidden. */
    val color: String? = null,
)

/**
 * Picks or edits one condition: what it checks, how text matches, and whether it is negated.
 * [onDelete] is null for a new condition.
 */
@Composable
internal fun ConditionSheet(
    start: Condition?,
    folders: List<FolderChoice>,
    suggest: suspend (String) -> List<MailSender>,
    onSave: (Condition) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var form by remember { mutableStateOf(ConditionForm.of(start)) }
    val condition = form.condition
    SheetFrame(
        if (start == null) "Add condition" else "Condition",
        onDismiss,
        done = UiAction(if (start == null) "Add" else "Save", enabled = condition != null) { condition?.let(onSave) },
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
            val people = rememberAddressSuggestions(form.value, form.kind.isAddress, suggest)
            // The chips keep their place while suggestions cover them, so the field never moves.
            Box {
                Column(
                    Modifier.alpha(if (people.isEmpty()) 1f else 0f),
                    verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
                ) {
                    ChipRow(ConditionKind.entries, form.kind, { it.label }, { chipSymbol(it.icon) }) {
                        if (people.isEmpty()) form = form.copy(kind = it)
                    }
                    HelpLine(
                        form.kind.label,
                        listOf(form.kind.help) + listOfNotNull(form.match.help.takeIf { form.kind.matchesText }),
                    )
                }
                if (people.isNotEmpty()) {
                    Box(Modifier.matchParentSize().clipToBounds(), contentAlignment = Alignment.BottomCenter) {
                        AddressSuggestionRows(people) { form = form.copy(value = it) }
                    }
                }
            }
            ConditionFields(form, folders) { form = it }
            SettingToggleRow("Doesn't match", form.negated, { form = form.copy(negated = it) })
        }
    }
}

@Composable
private fun ConditionFields(
    form: ConditionForm,
    folders: List<FolderChoice>,
    onChange: (ConditionForm) -> Unit,
) {
    when (form.kind) {
        ConditionKind.From, ConditionKind.To, ConditionKind.Cc -> {
            InputField(
                "Address",
                form.value,
                { onChange(form.copy(value = it)) },
                placeholder = "name@example.org, @example.org, or billing@",
                kind = InputKind.Email,
            )
        }

        ConditionKind.MailingList -> {
            InputField("List ID", form.value, { onChange(form.copy(value = it)) }, placeholder = "releases.example.org")
        }

        ConditionKind.Size -> {
            ChipRow(
                listOf(true, false),
                form.over,
                { if (it) "Over" else "Under" },
                { chipSymbol(if (it) Res.drawable.symbol_expand_less else Res.drawable.symbol_expand_more) },
            ) { onChange(form.copy(over = it)) }
            InputField("Size in KB", form.value, { onChange(form.copy(value = it)) }, placeholder = "500")
        }

        ConditionKind.InFolder -> {
            ChipRow(folders, folders.firstOrNull { it.id == form.folderId }, { it.path }, { folderGlyph(it) }) {
                onChange(form.copy(folderId = it.id))
            }
        }

        else -> {
            TextFields(form, onChange)
        }
    }
}

@Composable
private fun TextFields(
    form: ConditionForm,
    onChange: (ConditionForm) -> Unit,
) {
    if (form.kind == ConditionKind.Header) {
        InputField("Header name", form.header, { onChange(form.copy(header = it)) }, placeholder = "X-GitHub-Reason")
    }
    ChipRow(MatchKind.entries, form.match, { it.label }, { chipSymbol(it.icon) }) { onChange(form.copy(match = it)) }
    InputField(
        "Text",
        form.value,
        { onChange(form.copy(value = it)) },
        placeholder = if (form.match == MatchKind.Regex) "Run [0-9a-f]{7} failed" else "",
        note = form.patternProblem?.let { InputNote(it, valid = false) },
    )
}

/** One choice of [options] as chips that wrap, with [selected] on. */
@Composable
internal fun <T> ChipRow(
    options: List<T>,
    selected: T?,
    label: (T) -> String,
    leading: (T) -> (@Composable () -> Unit)? = { null },
    onChoose: (T) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.inlineGap)) {
        options.forEach { option ->
            Chip(label(option), { onChoose(option) }, selected = option == selected, leading = leading(option))
        }
    }
}

/** [resource] as a chip's leading icon. */
internal fun chipSymbol(resource: DrawableResource): @Composable () -> Unit =
    { Symbol(resource, size = ControlTokens.chipIconSize) }

/** A folder's chip icon in its color, as folder chips show it elsewhere. */
internal fun folderGlyph(folder: FolderChoice): @Composable () -> Unit =
    { FolderGlyph(FolderColor.named(folder.color), icon = folder.icon, size = ControlTokens.chipIconSize) }

/** The selected choice's name with a help tip that explains it in [paragraphs]. */
@Composable
internal fun HelpLine(
    title: String,
    paragraphs: List<String>,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = OtusColors.text2)
        InfoTip(InfoText(title, paragraphs))
    }
}

private val ConditionKind.isAddress: Boolean
    get() = this == ConditionKind.From || this == ConditionKind.To || this == ConditionKind.Cc
