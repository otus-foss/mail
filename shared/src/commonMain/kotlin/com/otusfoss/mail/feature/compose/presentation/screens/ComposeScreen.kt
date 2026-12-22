package com.otusfoss.mail.feature.compose.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_schedule_send
import com.otusfoss.core.designsystem.resources.symbol_signature
import com.otusfoss.core.designsystem.resources.symbol_visibility_off
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.isKeyboardUp
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.pages.elements.PageSurface
import com.otusfoss.core.designsystem.shared.rows.elements.Caption
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.presentation.actions.label
import com.otusfoss.mail.core.messages.presentation.actions.symbol
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.feature.compose.presentation.ComposeAttachments
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.RecipientField
import com.otusfoss.mail.feature.compose.presentation.SendQuestion
import com.otusfoss.mail.feature.compose.presentation.components.ComposeBottom
import com.otusfoss.mail.feature.compose.presentation.components.ComposeContent
import com.otusfoss.mail.feature.compose.presentation.components.ComposePanel
import com.otusfoss.mail.feature.compose.presentation.components.ReplyWaitSheet
import com.otusfoss.mail.feature.compose.presentation.components.SendLaterSheet
import com.otusfoss.mail.feature.compose.presentation.components.SendQuestionDialog
import com.otusfoss.mail.feature.compose.presentation.followBody
import com.otusfoss.mail.feature.compose.presentation.recipients
import com.otusfoss.mail.feature.compose.presentation.sendQuestions
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/**
 * A new message, reply, or forward as a page. Leaving it by Back or the chevron closes it through
 * [exits] and saves the draft if the user wrote anything. Schedule send only picks a time, which
 * shows above the bar; Send, after asking about a missing subject or file, hands the draft to
 * [exits] for that time or now and leaves the page. Discard stops saving and hands [exits] what
 * deletes the saved copy, to run once Undo has passed. [onRemind] asks when the draft comes back.
 * While the keyboard is up, a formatting row takes the action bar's place.
 */
@Composable
fun ComposeScreen(
    state: ComposeState,
    actions: ActionBehavior,
    recentFrom: List<String>,
    exits: ComposeExits,
    onRemind: () -> Unit,
) {
    val onClose = exits::close
    NavigationBackHandler(
        state = rememberNavigationEventState(currentInfo = NavigationEventInfo.None),
        onBackCompleted = onClose,
    )
    ComposeEffects(state)
    val draft = state.draft
    var shown by remember { mutableStateOf(draft.copyLines()) }
    var asking by remember { mutableStateOf(emptyList<SendQuestion>()) }
    var schedulingAt by remember { mutableStateOf(false) }
    var settingReminder by remember { mutableStateOf(false) }
    val discard = { exits.discarded(state.discard()) }
    val sendNow = { at: LocalDateTime? -> state.handOff()?.let { exits.send(it, at) } }
    // Asks the first question, whose answer goes on to the rest, or sends once none is left.
    val sendAfter = { questions: List<SendQuestion> ->
        if (questions.isEmpty()) sendNow(state.sendAt)
        asking = questions
    }
    PageSurface {
        ActionBarHost(
            bar = {
                ComposeBottom(
                    state,
                    actions,
                    keyboardUp = isKeyboardUp(),
                    onSend = { sendAfter(state.sendQuestions()) }.takeIf { state.canSend },
                    onDiscard = discard,
                    onChangeSchedule = { schedulingAt = true },
                    onChangeReminder = { settingReminder = true },
                )
            },
            Modifier.belowControlPanel(),
        ) { padding ->
            ComposePage(
                state,
                recentFrom,
                shown,
                onAddCc = { shown = shown + RecipientField.Cc }.takeIf { RecipientField.Cc !in shown },
                onClose = onClose,
                options =
                    options(
                        state,
                        RecipientField.Bcc in shown,
                        onSchedule = { schedulingAt = true },
                        onRemind = onRemind,
                        onRemindUnanswered = { settingReminder = true },
                        onToggleBcc = { shown = shown.toggled(RecipientField.Bcc, state) },
                        onDiscard = discard,
                    ),
                padding = padding,
            )
        }
    }
    SendPrompt(asking, state.attachments, onSend = sendAfter, onDismiss = { asking = emptyList() })
    if (schedulingAt) {
        SendLaterPrompt(state.maxDelaySeconds, state.sendAt, { state.sendAt = it }) { schedulingAt = false }
    }
    if (settingReminder) ReplyWaitSheet(state.reminder) { settingReminder = false }
}

/** Loads what the page needs and follows its edits while it shows. */
@Composable
private fun ComposeEffects(state: ComposeState) {
    LaunchedEffect(state) { state.loadIdentities() }
    LaunchedEffect(state) { state.followBody() }
    LaunchedEffect(state) { state.attachments.follow() }
    // Leaving the page by any route, Back or another page, saves what is new.
    DisposableEffect(state) { onDispose { state.close() } }
}

/** The panel, any notice, and the page's lines and body; [shown] says which copy lines show. */
@Composable
private fun ComposePage(
    state: ComposeState,
    recentFrom: List<String>,
    shown: Set<RecipientField>,
    onAddCc: (() -> Unit)?,
    onClose: () -> Unit,
    options: List<OptionsItem>,
    padding: PaddingValues,
) {
    Column(Modifier.fillMaxSize()) {
        ComposePanel(
            state,
            state.request.title,
            recentFrom,
            onBack = onClose,
            onAddCc = onAddCc,
            options = options,
        )
        state.notice?.let {
            Box(
                Modifier.pageSideInset(),
            ) { Caption(it, Modifier.padding(horizontal = PageTokens.textInset), heading = false) }
        }
        ComposeContent(state, shown, Modifier.weight(1f).pageSideInset(), padding)
    }
}

/** Asks the first of [questions], if any. [onSend] goes on with the rest once the user sends anyway. */
@Composable
private fun SendPrompt(
    questions: List<SendQuestion>,
    attachments: ComposeAttachments,
    onSend: (List<SendQuestion>) -> Unit,
    onDismiss: () -> Unit,
) {
    val question = questions.firstOrNull() ?: return
    SendQuestionDialog(
        question,
        onSend = { onSend(questions.drop(1)) },
        onAttach = attachments::attach.takeIf { attachments.canAttach },
        onDismiss = onDismiss,
    )
}

/**
 * The Send later sheet from now until [maxDelaySeconds] ahead, in the device's time zone. Choosing
 * sets the time Send uses, [chosen] until then, or none for Send now.
 */
@Composable
private fun SendLaterPrompt(
    maxDelaySeconds: Long,
    chosen: LocalDateTime?,
    onChoose: (LocalDateTime?) -> Unit,
    onDismiss: () -> Unit,
) {
    val now = remember { Clock.System.now() }
    val zone = TimeZone.currentSystemDefault()
    SendLaterSheet(
        now.toLocalDateTime(zone),
        (now + maxDelaySeconds.seconds).toLocalDateTime(zone),
        chosen,
        onChoose,
        onDismiss,
    )
}

/**
 * The ⋯ menu: Schedule send where the server can, Remind me once there is a draft, Remind if no reply,
 * Bcc, the signature switch, then discard.
 */
private fun options(
    state: ComposeState,
    bcc: Boolean,
    onSchedule: () -> Unit,
    onRemind: () -> Unit,
    onRemindUnanswered: () -> Unit,
    onToggleBcc: () -> Unit,
    onDiscard: () -> Unit,
): List<OptionsItem> =
    listOfNotNull(
        OptionsItem
            .Action(UiAction("Schedule send", Res.drawable.symbol_schedule_send, onClick = onSchedule), opens = true)
            .takeIf { state.maxDelaySeconds > 0 },
        OptionsItem
            .Action(UiAction(MailAction.RemindMe.label, MailAction.RemindMe.symbol, onClick = onRemind), opens = true)
            .takeIf { state.canRemind },
        OptionsItem
            .Action(
                UiAction("Remind if no reply", MailAction.RemindMe.symbol, onClick = onRemindUnanswered),
                opens = true,
            ).takeIf { state.reminder.offered },
        OptionsItem.Action(
            UiAction(if (bcc) "Remove Bcc" else "Add Bcc", Res.drawable.symbol_visibility_off, onClick = onToggleBcc),
        ),
        OptionsItem.Toggle("Signature", Res.drawable.symbol_signature, state.signatureOn, state::showSignature),
        OptionsItem.Divider,
        OptionsItem.Action(UiAction("Discard draft", Res.drawable.symbol_delete, onClick = onDiscard)),
    )

/** The copy lines a draft opens with: those that already hold people. */
private fun Draft.copyLines(): Set<RecipientField> =
    RecipientField.entries.filter { recipients(it).isNotEmpty() }.toSet()

/** Shows [field], or hides it and drops its people from the draft. */
private fun Set<RecipientField>.toggled(
    field: RecipientField,
    state: ComposeState,
): Set<RecipientField> {
    if (field !in this) return this + field
    state.recipients.clear(field)
    return this - field
}

private val ComposeRequest.title: String
    get() =
        when (this) {
            is ComposeRequest.New -> "New message"
            is ComposeRequest.Reply -> if (all) "Reply all" else "Reply"
            is ComposeRequest.FollowUp -> "Follow up"
            is ComposeRequest.Forward -> "Forward"
            is ComposeRequest.Resume -> from.title
        }
