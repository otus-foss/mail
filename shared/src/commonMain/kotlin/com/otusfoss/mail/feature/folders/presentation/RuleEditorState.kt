package com.otusfoss.mail.feature.folders.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.filing
import com.otusfoss.mail.feature.folders.presentation.components.ActionForm

/**
 * The rule a page's editor has open, and what saving and deleting it does. The editor closes at
 * once, and a rule that was not saved opens again with everything the user set. Pages `retain` this,
 * so an open rule survives a recreated activity, as after a change to the dark theme.
 */
@Stable
class RuleEditorState(
    val rules: FolderRulesState,
    private val toasts: ToastState,
) {
    var open by mutableStateOf<OpenRule?>(null)
        private set

    fun open(
        accountId: String,
        draft: RuleDraft,
    ) {
        open = OpenRule(accountId, draft)
    }

    fun close() {
        open = null
    }

    /** Saves [rule], and then moves the Inbox and Archive mail it matches when [moveExisting]. */
    fun save(
        rule: MailRule,
        moveExisting: Boolean,
    ) {
        val saved = open ?: return
        close()
        rules.submitRules(
            saved.accountId,
            onSaved = {
                rule.filing?.takeIf { moveExisting }?.let { (folderId, chip) ->
                    rules.moveExisting(saved.accountId, folderId, chip)
                }
            },
            // The user may have opened another rule meanwhile; that one stays.
            onFailed = { reason -> open = open ?: saved.refused(reason) },
        ) { list -> list.filterNot { it.id == rule.id } + rule }
    }

    /** Deletes the open rule and offers to undo it. */
    fun delete() {
        val deleted = open ?: return
        val rule = deleted.draft.base ?: return
        close()
        val undo = UiAction("Undo") { restore(deleted.accountId, rule) }
        rules.submitRules(
            deleted.accountId,
            onSaved = { toasts.show(ToastMessage("Rule deleted", undo)) },
        ) { list -> list.filterNot { it.id == rule.id } }
    }

    internal fun restore(
        accountId: String,
        rule: MailRule,
    ) {
        rules.submitRules(
            accountId,
            onFailed = { reason -> toasts.show(ToastMessage("Couldn't restore the rule. $reason")) },
            asks = false,
        ) { list -> list.filterNot { it.id == rule.id } + rule.copy(rev = rule.rev + REVS_PAST_DELETE) }
    }

    private companion object {
        /** The delete took the next rev, and only a higher one brings the rule back on every account. */
        const val REVS_PAST_DELETE = 2
    }
}

/** A rule open in the editor: its account, the draft, and which part of it a sheet edits. */
@Stable
class OpenRule(
    val accountId: String,
    start: RuleDraft,
    /** Why the last save was refused; null before one, and when the user kept edits made elsewhere. */
    val refusal: String? = null,
) {
    var draft by mutableStateOf(start)
    var part by mutableStateOf<RulePart?>(null)

    /** Whether the user wants the mail already here moved too: a new rule starts with it, a changed one without. */
    var moveExisting by mutableStateOf(start.base == null)

    internal fun refused(reason: String?): OpenRule =
        OpenRule(accountId, draft, reason).also { it.moveExisting = moveExisting }
}

/** Which part of the rule a nested sheet edits: a condition by place, or an action by index, -1 for a new one. */
sealed interface RulePart {
    /** [form] is what the user typed so far, or null while it is as the rule has it. */
    data class Condition(
        val at: ConditionAt,
        val form: ConditionForm? = null,
    ) : RulePart

    /** [form] is what the user picked so far, or null while it is as the rule has it. */
    data class Action(
        val index: Int,
        val form: ActionForm? = null,
    ) : RulePart
}
