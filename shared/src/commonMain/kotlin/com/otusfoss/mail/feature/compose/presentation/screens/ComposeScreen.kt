package com.otusfoss.mail.feature.compose.presentation.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.resources.symbol_delete
import com.otusfoss.core.designsystem.resources.symbol_hourglass_empty
import com.otusfoss.core.designsystem.resources.symbol_notes
import com.otusfoss.core.designsystem.resources.symbol_schedule_send
import com.otusfoss.core.designsystem.resources.symbol_signature
import com.otusfoss.core.designsystem.resources.symbol_visibility_off
import com.otusfoss.core.designsystem.shared.actionbar.components.ActionBarHost
import com.otusfoss.core.designsystem.shared.actionbar.components.barReach
import com.otusfoss.core.designsystem.shared.actionbar.elements.BarFade
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.input.elements.isKeyboardUp
import com.otusfoss.core.designsystem.shared.overlays.components.OptionsItem
import com.otusfoss.core.designsystem.shared.pages.components.PageNotice
import com.otusfoss.core.designsystem.shared.pages.components.belowControlPanel
import com.otusfoss.core.designsystem.shared.pages.components.pageSideInset
import com.otusfoss.core.designsystem.shared.pages.elements.PageSurface
import com.otusfoss.core.designsystem.shared.panels.components.PanelMotion
import com.otusfoss.core.designsystem.shared.rows.components.CollapsibleValue
import com.otusfoss.core.designsystem.theme.tokens.core.Sizes
import com.otusfoss.core.designsystem.theme.tokens.layout.PageTokens
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.presentation.actions.label
import com.otusfoss.mail.core.messages.presentation.actions.symbol
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.presentation.TemplatesState
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.CopyLines
import com.otusfoss.mail.feature.compose.presentation.HeaderField
import com.otusfoss.mail.feature.compose.presentation.RecipientField
import com.otusfoss.mail.feature.compose.presentation.SendQuestion
import com.otusfoss.mail.feature.compose.presentation.canRemind
import com.otusfoss.mail.feature.compose.presentation.canSend
import com.otusfoss.mail.feature.compose.presentation.components.ComposeBottom
import com.otusfoss.mail.feature.compose.presentation.components.ComposeContent
import com.otusfoss.mail.feature.compose.presentation.components.ComposeDetails
import com.otusfoss.mail.feature.compose.presentation.components.ComposePanel
import com.otusfoss.mail.feature.compose.presentation.components.ComposeRoom
import com.otusfoss.mail.feature.compose.presentation.components.ComposeSheet
import com.otusfoss.mail.feature.compose.presentation.components.OpenSheet
import com.otusfoss.mail.feature.compose.presentation.components.PanelOverPage
import com.otusfoss.mail.feature.compose.presentation.components.SendQuestionDialog
import com.otusfoss.mail.feature.compose.presentation.components.rememberComposeRoom
import com.otusfoss.mail.feature.compose.presentation.followBody
import com.otusfoss.mail.feature.compose.presentation.sendQuestions
import kotlinx.datetime.LocalDateTime

/**
 * A new message, reply, or forward as a page. Leaving it by Back or the chevron closes it through
 * [exits] and saves the draft if the user wrote anything. Schedule send only picks a time, which
 * shows above the bar; Send, after asking about a missing subject or file, hands the draft to
 * [exits] for that time or now and leaves the page. Discard stops saving and hands [exits] what
 * deletes the saved copy, to run once Undo has passed. [onRemind] asks when the draft comes back.
 * Templates, in the ⋯ menu, inserts one of [templates] or saves the text as one. While the keyboard
 * is up, a formatting row takes the action bar's place.
 */
@Composable
fun ComposeScreen(
    state: ComposeState,
    actions: ActionBehavior,
    recentFrom: List<String>,
    exits: ComposeExits,
    templates: TemplatesState,
    onRemind: () -> Unit,
) {
    val onClose = exits::close
    NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    ComposeEffects(state)
    val room = rememberComposeRoom()
    val copies = retain(state) { CopyLines(state) }
    LaunchedEffect(state.draft.bcc, state.draft.from) { copies.followBcc() }
    var asking by remember { mutableStateOf(emptyList<SendQuestion>()) }
    var sheet by remember { mutableStateOf<ComposeSheet?>(null) }
    val discard = { exits.discarded(state.discard()) }
    val sendNow = { at: LocalDateTime? -> state.handOff()?.let { exits.send(it, at) } }
    // Asks the first question, whose answer goes on to the rest, or sends once none is left.
    val sendAfter = { questions: List<SendQuestion> ->
        if (questions.isEmpty()) sendNow(state.sendAt)
        asking = questions
    }
    val send = { if (state.recipients.finish()) sendAfter(state.sendQuestions()) }
    PageSurface {
        ActionBarHost(
            bar = {
                ComposeBottom(
                    state,
                    actions,
                    keyboardUp = isKeyboardUp(),
                    onSend = send.takeIf { state.canSend },
                    onDiscard = discard,
                    onSchedule = { sheet = ComposeSheet.SendLater },
                    room = room,
                )
            },
            Modifier.belowControlPanel(),
            fades = false,
        ) { padding ->
            val menu =
                MenuActions(
                    open = { sheet = it },
                    remind = onRemind,
                    toggleBcc = { copies.toggle(RecipientField.Bcc) },
                    discard = discard,
                )
            ComposePage(state, copies, room, padding) {
                ComposePanel(
                    state,
                    state.request.title,
                    recentFrom,
                    onBack = onClose,
                    onAddCc = { copies.show(RecipientField.Cc) }.takeIf { RecipientField.Cc !in copies.shown },
                    options = options(state, RecipientField.Bcc in copies.shown, menu),
                    motion =
                        PanelMotion(expansion = room.expansion) {
                            ComposeDetails(state, recentFrom, room, menu.open)
                        },
                )
            }
        }
    }
    SendPrompt(asking, state, onSend = sendAfter, onDismiss = { asking = emptyList() })
    OpenSheet(sheet, state, templates) { sheet = null }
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

/** The [panel] over any notice and the page's lines and body; [copies] say which lines of people show. */
@Composable
private fun ComposePage(
    state: ComposeState,
    copies: CopyLines,
    room: ComposeRoom,
    padding: PaddingValues,
    panel: @Composable () -> Unit,
) {
    PanelOverPage(room, padding.barReach(), panel) {
        Box {
            Column {
                CollapsibleValue(state.notice, Modifier.pageSideInset()) {
                    PageNotice(
                        Res.drawable.symbol_cloud_off,
                        it,
                        Modifier.padding(top = Sizes.chipOverhang, bottom = PageTokens.rowGap),
                    )
                }
                ComposeContent(state, copies.shown, Modifier.weight(1f).pageSideInset(), padding, room)
            }
            BarFade(padding.calculateBottomPadding())
        }
    }
}

/** Asks the first of [questions], if any. [onSend] goes on with the rest once the user sends anyway. */
@Composable
private fun SendPrompt(
    questions: List<SendQuestion>,
    state: ComposeState,
    onSend: (List<SendQuestion>) -> Unit,
    onDismiss: () -> Unit,
) {
    val question = questions.firstOrNull() ?: return
    SendQuestionDialog(
        question,
        onSend = { onSend(questions.drop(1)) },
        onAddSubject = { state.focus.next = HeaderField.Subject },
        onAttach = state.attachments::attach.takeIf { state.attachments.canAttach },
        onDismiss = onDismiss,
    )
}

/**
 * The ⋯ menu, which runs [menu]: Schedule send where the server can, Remind me once there is a draft,
 * Remind if no reply, Templates, Bcc, the signature switch, then discard.
 */
private fun options(
    state: ComposeState,
    bcc: Boolean,
    menu: MenuActions,
): List<OptionsItem> =
    listOfNotNull(
        OptionsItem
            .Action(
                UiAction("Schedule send", Res.drawable.symbol_schedule_send) { menu.open(ComposeSheet.SendLater) },
                opens = true,
            ).takeIf { state.maxDelaySeconds > 0 },
        OptionsItem
            .Action(
                UiAction(MailAction.RemindMe.label, MailAction.RemindMe.symbol, onClick = menu.remind),
                opens = true,
            ).takeIf { state.canRemind },
        OptionsItem.Action(
            UiAction("Remind if no reply", Res.drawable.symbol_hourglass_empty) { menu.open(ComposeSheet.ReplyWait) },
            opens = true,
        ),
        OptionsItem.Action(
            UiAction("Templates", Res.drawable.symbol_notes) { menu.open(ComposeSheet.Templates) },
            opens = true,
        ),
        OptionsItem.Action(
            UiAction(
                if (bcc) "Remove Bcc" else "Add Bcc",
                Res.drawable.symbol_visibility_off,
                onClick = menu.toggleBcc,
            ),
        ),
        OptionsItem.Toggle("Signature", Res.drawable.symbol_signature, state.signatureOn, state::showSignature),
        OptionsItem.Space,
        OptionsItem.Action(UiAction("Discard draft", Res.drawable.symbol_delete, onClick = menu.discard)),
    )

/** What the ⋯ menu's entries run. */
private class MenuActions(
    val open: (ComposeSheet) -> Unit,
    val remind: () -> Unit,
    val toggleBcc: () -> Unit,
    val discard: () -> Unit,
)

private val ComposeRequest.title: String
    get() =
        when (this) {
            is ComposeRequest.New -> "New message"
            is ComposeRequest.Reply -> if (all) "Reply all" else "Reply"
            is ComposeRequest.FollowUp -> "Follow up"
            is ComposeRequest.Forward -> "Forward"
            is ComposeRequest.Resume -> from.title
        }
