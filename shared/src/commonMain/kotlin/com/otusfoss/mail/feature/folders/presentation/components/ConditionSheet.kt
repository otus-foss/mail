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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.shared.controls.elements.Chip
import com.otusfoss.core.designsystem.shared.controls.elements.ChipRole
import com.otusfoss.core.designsystem.shared.controls.elements.Symbol
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.InfoExample
import com.otusfoss.core.designsystem.shared.feedback.components.InfoText
import com.otusfoss.core.designsystem.shared.feedback.components.InfoTip
import com.otusfoss.core.designsystem.shared.input.components.AmountField
import com.otusfoss.core.designsystem.shared.input.elements.InputField
import com.otusfoss.core.designsystem.shared.input.elements.InputKind
import com.otusfoss.core.designsystem.shared.input.elements.InputNote
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.rows.components.RowDensity
import com.otusfoss.core.designsystem.shared.selection.components.Dropdown
import com.otusfoss.core.designsystem.shared.selection.components.PickMark
import com.otusfoss.core.designsystem.shared.selection.components.PickRow
import com.otusfoss.core.designsystem.shared.selection.components.PickerChip
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.controls.ControlTokens
import com.otusfoss.core.designsystem.theme.tokens.core.Spacing
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.presentation.ConditionForm
import com.otusfoss.mail.feature.folders.presentation.ConditionKind
import com.otusfoss.mail.feature.folders.presentation.SizeUnit
import com.otusfoss.mail.feature.folders.presentation.help
import com.otusfoss.mail.feature.folders.presentation.testLabel
import com.otusfoss.mail.feature.folders.presentation.tests
import org.jetbrains.compose.resources.DrawableResource

/**
 * Picks or edits one condition: what it checks, and how, as [form] holds it. [onDelete] is null for
 * a new condition, which opens with the keyboard up.
 */
@Composable
internal fun ConditionSheet(
    form: ConditionForm,
    onForm: (ConditionForm) -> Unit,
    suggest: PeopleLookup,
    onSave: (Condition) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val condition = form.condition
    val field = remember { FocusRequester() }
    val new = onDelete == null
    var typing by remember { mutableStateOf(new) }
    val keyboard = LocalSoftwareKeyboardController.current
    SheetFrame(
        if (new) "Add condition" else "Condition",
        onDismiss,
        done = UiAction(if (new) "Add" else "Save", enabled = condition != null) { condition?.let(onSave) },
        leadingAction =
            onDelete?.let { delete ->
                { SheetHeaderAction("Remove", delete, icon = Res.drawable.symbol_delete) }
            },
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            ChipRow(ConditionKind.entries, form.kind, { it.label }, { chipSymbol(it.icon) }) {
                typing = true
                onForm(form.withKind(it))
            }
            HelpLine(
                form.kind.label,
                listOf(form.kind.help) + listOfNotNull(form.match.help.takeIf { form.kind.matchesText }),
                form.kind.examples,
            )
            ConditionFields(form, suggest, Modifier.focusRequester(field), onForm)
            // Inside the sheet's content, since a page composes after the sheet that opens it.
            LaunchedEffect(form.kind) {
                if (typing && form.kind.hasField) {
                    // The field joins the layout on the next frame.
                    withFrameNanos {}
                    field.requestFocus()
                    keyboard?.show()
                }
            }
        }
    }
}

/** The fields [form]'s kind needs, the first of them with [first], which takes the keyboard. */
@Composable
private fun ConditionFields(
    form: ConditionForm,
    suggest: PeopleLookup,
    first: Modifier,
    onChange: (ConditionForm) -> Unit,
) {
    if (form.kind.matchesText) {
        TextFields(form, first, onChange)
        return
    }
    TestPicker(form, onChange)
    when (form.kind) {
        ConditionKind.MailingList -> {
            InputField(
                "List ID",
                form.value,
                { onChange(form.copy(value = it)) },
                first,
                placeholder = "releases.example.org",
            )
        }

        ConditionKind.Size -> {
            AmountField(
                "Size",
                form.value,
                { onChange(form.copy(value = it)) },
                form.sizeUnit,
                SizeUnit.entries,
                { it.label },
                { onChange(form.copy(sizeUnit = it)) },
                first,
                placeholder = "500",
            )
        }

        ConditionKind.KnownSender -> {}

        else -> {
            AddressField(form.value, suggest, first) { onChange(form.copy(value = it)) }
        }
    }
}

@Composable
private fun TextFields(
    form: ConditionForm,
    first: Modifier,
    onChange: (ConditionForm) -> Unit,
) {
    val named = form.kind == ConditionKind.Header
    if (named) {
        InputField(
            "Header name",
            form.header,
            { onChange(form.copy(header = it)) },
            first,
            placeholder = "X-GitHub-Reason",
        )
    }
    TestPicker(form, onChange)
    InputField(
        "Text",
        form.value,
        { onChange(form.copy(value = it)) },
        if (named) Modifier else first,
        placeholder = if (form.match == MatchKind.Regex) "Run [0-9a-f]{7} failed" else "",
        note = form.patternProblem?.let { InputNote(it, valid = false) },
    )
}

/** How the value is tested, such as "Doesn't contain", as a pill that lists every way under it. */
@Composable
private fun TestPicker(
    form: ConditionForm,
    onChange: (ConditionForm) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        PickerChip(emptyList(), form.testLabel, { open = true })
        if (open) {
            Dropdown({ open = false }) {
                form.tests.forEach { test ->
                    PickRow(test.testLabel, null, PickMark(test == form), {
                        open = false
                        onChange(test)
                    }, density = RowDensity.Compact)
                }
            }
        }
    }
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
            Chip(
                label(option),
                { onChoose(option) },
                selected = option == selected,
                role = ChipRole.Radio,
                leading = leading(option),
            )
        }
    }
}

/** [resource] as a chip's leading icon. */
internal fun chipSymbol(resource: DrawableResource): @Composable () -> Unit =
    { Symbol(resource, size = ControlTokens.chipIconSize) }

/** The selected choice's name with a help tip that explains it in [paragraphs]. */
@Composable
internal fun HelpLine(
    title: String,
    paragraphs: List<String>,
    examples: List<InfoExample>,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), color = OtusColors.text2)
        InfoTip(InfoText(title, paragraphs, examples))
    }
}
