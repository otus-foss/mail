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
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RulePhase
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

/**
 * Creates or edits one rule. [others] are the account's other rules, for a new rule's place at
 * the end. [onDelete] is null for a new rule.
 */
@Composable
internal fun RuleEditorSheet(
    start: RuleDraft,
    others: List<MailRule>,
    folders: List<FolderChoice>,
    suggest: suspend (String) -> List<MailSender>,
    onSave: (MailRule) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    var draft by remember { mutableStateOf(start) }
    var part by remember { mutableStateOf<RulePart?>(null) }
    val names = { id: String -> folders.firstOrNull { it.id == id }?.path }
    when (val editing = part) {
        is RulePart.Condition -> {
            ConditionSheet(
                draft.conditions.getOrNull(editing.index),
                folders,
                suggest,
                onSave = { condition ->
                    draft = draft.copy(conditions = draft.conditions.replacedAt(editing.index, condition))
                    part = null
                },
                onDelete =
                    { draft = draft.copy(conditions = draft.conditions.removedAt(editing.index)) }.takeIf {
                        editing.index >=
                            0
                    },
                onDismiss = { part = null },
            )
        }

        is RulePart.Action -> {
            ActionSheet(
                draft.actions.getOrNull(editing.index),
                folders,
                onSave = { action ->
                    draft = draft.copy(actions = draft.actions.replacedAt(editing.index, action))
                    part = null
                },
                onDelete =
                    { draft = draft.copy(actions = draft.actions.removedAt(editing.index)) }.takeIf {
                        editing.index >=
                            0
                    },
                onDismiss = { part = null },
            )
        }

        null -> {
            val rule = draft.toRule(others)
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
                    EditorBody(draft, names, onChange = { draft = it }, onOpen = { part = it })
                }
            }
        }
    }
}

@Composable
private fun EditorBody(
    draft: RuleDraft,
    names: (String) -> String?,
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
    SettingToggleRow("On", draft.enabled, { onChange(draft.copy(enabled = it)) })
    if (draft.phase == RulePhase.Phone) {
        SettingToggleRow("Skip the phone rules after this", draft.stop, { onChange(draft.copy(stop = it)) })
    }
}

/** The list with [item] at [index], or added at the end for -1. */
private fun <T> List<T>.replacedAt(
    index: Int,
    item: T,
): List<T> = if (index < 0) this + item else mapIndexed { at, old -> if (at == index) item else old }

private fun <T> List<T>.removedAt(index: Int): List<T> = filterIndexed { at, _ -> at != index }
