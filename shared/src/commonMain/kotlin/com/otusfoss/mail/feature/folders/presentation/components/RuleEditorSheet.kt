package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.otusfoss.core.designsystem.mail.folders.components.AddRuleChip
import com.otusfoss.core.designsystem.mail.folders.components.RuleChip
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.settings.components.SettingToggleRow
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.chipLine

/** Which part of the rule a nested sheet edits: a condition or action by index, or a new one at -1. */
private sealed interface RulePart {
    data class Condition(
        val index: Int,
    ) : RulePart

    data class Action(
        val index: Int,
    ) : RulePart
}

/** The account's other rules, for a new rule's place at the end, and how often its server forwards one mail. */
internal data class OtherRules(
    val rules: List<MailRule>,
    /** Null when the server sets no limit. */
    val maxForwards: Int? = null,
)

/** Creates or edits one rule. [onDelete] is null for a new rule. */
@Composable
internal fun RuleEditorSheet(
    start: RuleDraft,
    others: OtherRules,
    folders: List<FolderChoice>,
    suggest: PeopleLookup,
    onSave: (MailRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(start) }
    var part by remember { mutableStateOf<RulePart?>(null) }
    val names = { id: String -> folders.firstOrNull { it.id == id }?.path }
    part?.let { editing ->
        PartSheet(editing, draft, folders, suggest, onChange = { draft = it }, onClose = { part = null })
        return
    }
    val rule = draft.toRule(others.rules)
    SheetFrame(
        if (start.base == null) "New rule" else "Rule",
        onDismiss,
        done = UiAction("Save", enabled = rule != null) { rule?.let(onSave) },
        leadingAction =
            onDelete?.let { delete ->
                { done -> SheetHeaderAction("Delete", { delete().also { done() } }) }
            },
    ) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            val note = draft.forwardNote(others.rules, others.maxForwards)
            EditorBody(draft, names, note, { draft = it }, { part = it })
        }
    }
}

/** The nested sheet that edits [editing] in [draft], or adds it at index -1. */
@Composable
private fun PartSheet(
    editing: RulePart,
    draft: RuleDraft,
    folders: List<FolderChoice>,
    suggest: PeopleLookup,
    onChange: (RuleDraft) -> Unit,
    onClose: () -> Unit,
) {
    when (editing) {
        is RulePart.Condition -> {
            val at = editing.index
            ConditionSheet(
                draft.conditions.getOrNull(at),
                suggest,
                onSave = { onChange(draft.copy(conditions = draft.conditions.replacedAt(at, it))).also { onClose() } },
                onDelete =
                    if (at >=
                        0
                    ) {
                        ({ onChange(draft.copy(conditions = draft.conditions.removedAt(at))) })
                    } else {
                        null
                    },
                onDismiss = onClose,
            )
        }

        is RulePart.Action -> {
            val at = editing.index
            ActionSheet(
                draft.actions.getOrNull(at),
                folders,
                onSave = { onChange(draft.copy(actions = draft.actions.replacedAt(at, it))).also { onClose() } },
                onDelete = if (at >= 0) ({ onChange(draft.copy(actions = draft.actions.removedAt(at))) }) else null,
                onDismiss = onClose,
            )
        }
    }
}

@Composable
private fun EditorBody(
    draft: RuleDraft,
    names: (String) -> String?,
    forwardNote: String?,
    onChange: (RuleDraft) -> Unit,
    onOpen: (RulePart) -> Unit,
) {
    Text("When", color = OtusColors.text2)
    if (draft.conditions.size > 1) {
        ChipRow(
            listOf(false, true),
            draft.any,
            { if (it) "Any matches" else "All match" },
        ) { onChange(draft.copy(any = it)) }
    }
    draft.conditions.forEachIndexed { index, condition ->
        RuleChip(condition.chipLine(names), Modifier.fillMaxWidth()) { onOpen(RulePart.Condition(index)) }
    }
    AddRuleChip("Add condition", { onOpen(RulePart.Condition(-1)) }, Modifier.fillMaxWidth())
    Text("Then", color = OtusColors.text2)
    draft.actions.forEachIndexed { index, action ->
        RuleChip(action.chipLine(names), Modifier.fillMaxWidth()) { onOpen(RulePart.Action(index)) }
    }
    AddRuleChip("Add action", { onOpen(RulePart.Action(-1)) }, Modifier.fillMaxWidth())
    draft.problem()?.takeIf { draft.conditions.isNotEmpty() && draft.actions.isNotEmpty() }?.let {
        Text(it, color = OtusColors.text2)
    }
    forwardNote?.let { Text(it, color = OtusColors.text2) }
    SettingToggleRow("On", draft.enabled, { onChange(draft.copy(enabled = it)) })
    draft.runsOn?.let { Text(it.label, color = OtusColors.text2) }
}

/** The list with [item] at [index], or added at the end for -1. */
private fun <T> List<T>.replacedAt(
    index: Int,
    item: T,
): List<T> = if (index < 0) this + item else mapIndexed { at, old -> if (at == index) item else old }

private fun <T> List<T>.removedAt(index: Int): List<T> = filterIndexed { at, _ -> at != index }
