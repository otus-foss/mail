package com.otusfoss.mail.feature.folders.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.otusfoss.core.designsystem.mail.folders.components.RuleGroupCard
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.components.SheetHeaderAction
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleCheck
import com.otusfoss.mail.feature.folders.presentation.ConditionAt
import com.otusfoss.mail.feature.folders.presentation.RuleDraft
import com.otusfoss.mail.feature.folders.presentation.RuleFolders
import com.otusfoss.mail.feature.folders.presentation.chipLine
import com.otusfoss.mail.feature.folders.presentation.parts
import com.otusfoss.mail.feature.folders.presentation.removedAt
import com.otusfoss.mail.feature.folders.presentation.replacedAt

/** Which part of the rule a nested sheet edits: a condition by place, or an action by index, -1 for a new one. */
private sealed interface RulePart {
    data class Condition(
        val at: ConditionAt,
    ) : RulePart

    data class Action(
        val index: Int,
    ) : RulePart
}

/**
 * The account's other rules, for a new rule's place at the end, how often its server forwards one
 * mail, and how to [check] a rule with the server before it is saved.
 */
internal data class OtherRules(
    val rules: List<MailRule>,
    /** Null when the server sets no limit. */
    val maxForwards: Int? = null,
    val check: suspend (MailRule) -> RuleCheck = { RuleCheck.Unchecked },
)

/** Creates or edits one rule. [onDelete] is null for a new rule. */
@Composable
internal fun RuleEditorSheet(
    start: RuleDraft,
    others: OtherRules,
    folders: RuleFolders,
    suggest: PeopleLookup,
    onSave: (MailRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(start) }
    var part by remember { mutableStateOf<RulePart?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val rule = draft.toRule(others.rules)
    val check = rememberRuleCheck(rule, others.check)
    SheetFrame(
        if (start.base == null) "New rule" else "Rule",
        onDismiss,
        done =
            UiAction("Save", enabled = rule != null && check.allowsSave) {
                if (deleting) onDelete?.invoke() else rule?.let(onSave)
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
                .sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            val note = draft.forwardNote(others.rules, others.maxForwards)
            EditorBody(draft, folders::name, listOfNotNull(note, check.text()), { draft = it }, { part = it })
        }
        // Opened from the editor's content, a part's sheet shows as a page of this one.
        part?.let { editing ->
            PartSheet(editing, draft, folders, suggest, onChange = { draft = it }, onClose = { part = null })
        }
    }
}

/** The nested sheet that edits [editing] in [draft], or adds it at index -1. */
@Composable
private fun PartSheet(
    editing: RulePart,
    draft: RuleDraft,
    folders: RuleFolders,
    suggest: PeopleLookup,
    onChange: (RuleDraft) -> Unit,
    onClose: () -> Unit,
) {
    val save = { changed: RuleDraft ->
        onChange(changed)
        onClose()
    }
    when (editing) {
        is RulePart.Condition -> {
            val at = editing.at
            ConditionSheet(
                draft.conditionAt(at),
                suggest,
                onSave = { save(draft.with(at, it)) },
                onDelete = if (at.index >= 0) ({ save(draft.without(at)) }) else null,
                onDismiss = onClose,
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
                onDismiss = onClose,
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
