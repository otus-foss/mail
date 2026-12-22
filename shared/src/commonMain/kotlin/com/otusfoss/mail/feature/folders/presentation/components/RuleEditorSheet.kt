package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import com.otusfoss.core.designsystem.mail.folders.components.RuleGroupCard
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetInset
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetRowInset
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.filing
import com.otusfoss.mail.feature.folders.presentation.ConditionAt
import com.otusfoss.mail.feature.folders.presentation.ConditionForm
import com.otusfoss.mail.feature.folders.presentation.OpenRule
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.RuleFolders
import com.otusfoss.mail.feature.folders.presentation.RulePart
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.parts
import com.otusfoss.mail.feature.folders.presentation.removedAt
import com.otusfoss.mail.feature.folders.presentation.replacedAt

/** Creates or edits the rule in [open]. [onDelete] is null for a new rule. */
@Composable
internal fun RuleEditorSheet(
    open: OpenRule,
    others: OtherRules,
    folders: RuleFolders,
    suggest: PeopleLookup,
    onSave: (MailRule, moveExisting: Boolean) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val draft = open.draft
    var deleting by remember { mutableStateOf(false) }
    val rule = draft.toRule(others.rules)
    val check = rememberRuleCheck(rule, others.check)
    val existing = rememberExistingCount(rule?.filing) { (folderId, chip) -> others.existingCount(folderId, chip) }
    SheetFrame(
        if (draft.base == null) "New rule" else "Rule",
        onDismiss,
        done =
            UiAction("Save", enabled = rule != null && check.allowsSave) {
                if (deleting) {
                    onDelete?.invoke()
                } else if (rule != null) {
                    onSave(rule, open.moveExisting && (existing ?: 0) > 0)
                }
            },
        leadingAction =
            onDelete?.let {
                { done ->
                    val delete = {
                        deleting = true
                        done()
                    }
                    SheetHeaderAction("Delete", delete, icon = Res.drawable.symbol_delete)
                }
            },
    ) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(bottom = SheetTokens.inset),
        ) {
            Column(Modifier.sheetInset(), verticalArrangement = Arrangement.spacedBy(SheetTokens.gap)) {
                open.refusal?.let { Text(it) }
                val note = draft.forwardNote(others.rules, others.maxForwards)
                val notes = listOfNotNull(note, check.text())
                EditorBody(draft, folders::name, notes, { open.draft = it }, { open.part = it })
            }
            MoveExistingSwitch(existing, open.moveExisting, Modifier.sheetRowInset()) { open.moveExisting = it }
        }
        // Opened from the editor's content, a part's sheet shows as a page of this one.
        open.part?.let { PartSheet(it, open, folders, suggest) }
    }
}

/** The nested sheet that edits [editing] in [open]'s draft, or adds it at index -1. */
@Composable
private fun PartSheet(
    editing: RulePart,
    open: OpenRule,
    folders: RuleFolders,
    suggest: PeopleLookup,
) {
    val draft = open.draft
    val close = { open.part = null }
    val save = { changed: RuleDraft ->
        open.draft = changed
        close()
    }
    when (editing) {
        is RulePart.Condition -> {
            val at = editing.at
            ConditionSheet(
                editing.form ?: ConditionForm.of(draft.conditionAt(at)),
                onForm = { open.part = editing.copy(form = it) },
                suggest,
                onSave = { save(draft.with(at, it)) },
                onDelete = if (at.index >= 0) ({ save(draft.without(at)) }) else null,
                onDismiss = close,
            )
        }

        is RulePart.Action -> {
            val at = editing.index
            ActionSheet(
                draft.actions.getOrNull(at),
                folders,
                onSave = { save(draft.copy(actions = draft.actions.replacedAt(at, it))) },
                onDelete =
                    if (at >= 0) {
                        { save(draft.copy(actions = draft.actions.removedAt(at))) }
                    } else {
                        null
                    },
                onDismiss = close,
            )
        }
    }
}

@Composable
private fun EditorBody(
    draft: RuleDraft,
    names: (String) -> String?,
    notes: List<String>,
    onChange: (RuleDraft) -> Unit,
    onOpen: (RulePart) -> Unit,
) {
    Text("If", color = OtusColors.text2)
    if (draft.conditions.size > 1) MatchRow(draft.any) { onChange(draft.copy(any = it)) }
    draft.conditions.forEachIndexed { index, condition ->
        val parts = condition.parts
        if (parts == null) {
            ConditionChip(condition, names) { onOpen(RulePart.Condition(ConditionAt(index))) }
        } else {
            RuleGroupCard(Modifier.fillMaxWidth()) {
                if (parts.size > 1) MatchRow(condition is Condition.AnyOf) { onChange(draft.withGroupAny(index, it)) }
                parts.forEachIndexed { at, part ->
                    ConditionChip(part, names) { onOpen(RulePart.Condition(ConditionAt(at, index))) }
                }
                AddRuleChip(
                    "Add condition",
                    { onOpen(RulePart.Condition(ConditionAt(-1, index))) },
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(SheetTokens.gap)) {
        AddRuleChip("Add condition", { onOpen(RulePart.Condition(ConditionAt(-1))) }, Modifier.weight(1f))
        if (draft.conditions.isNotEmpty()) {
            AddRuleChip("Add group", { onOpen(RulePart.Condition(ConditionAt(-1, -1))) }, Modifier.weight(1f))
        }
    }
    Text("Then", color = OtusColors.text2)
    draft.actions.forEachIndexed { index, action ->
        RuleChip(action.chipLine(names), Modifier.fillMaxWidth(), sentence = true) { onOpen(RulePart.Action(index)) }
    }
    AddRuleChip("Add action", { onOpen(RulePart.Action(-1)) }, Modifier.fillMaxWidth())
    draft.problem()?.takeIf { draft.conditions.isNotEmpty() && draft.actions.isNotEmpty() }?.let {
        Text(it, color = OtusColors.text2)
    }
    notes.forEach { Text(it, color = OtusColors.text2) }
    draft.runsOn?.label?.let { Text(it, color = OtusColors.text2) }
}

/** Whether a rule or group needs all of its conditions or any one of them. */
@Composable
private fun MatchRow(
    any: Boolean,
    onChange: (Boolean) -> Unit,
) {
    ChipRow(listOf(false, true), any, { if (it) "Any matches" else "All match" }, onChoose = onChange)
}

@Composable
private fun ConditionChip(
    condition: Condition,
    names: (String) -> String?,
    onClick: () -> Unit,
) {
    RuleChip(condition.chipLine(names), Modifier.fillMaxWidth(), sentence = true, onClick = onClick)
}
