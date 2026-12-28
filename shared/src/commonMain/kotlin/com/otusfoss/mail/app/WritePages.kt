package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.pages.components.Subpage
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.SendIdentityKey
import com.otusfoss.mail.core.settings.domain.newTemplateId
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.Outgoing
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
import com.otusfoss.mail.feature.compose.presentation.SignatureEditorState
import com.otusfoss.mail.feature.compose.presentation.TEMPLATE_NOT_SAVED
import com.otusfoss.mail.feature.compose.presentation.TemplateEditorState
import com.otusfoss.mail.feature.compose.presentation.key
import com.otusfoss.mail.feature.compose.presentation.reopening
import com.otusfoss.mail.feature.compose.presentation.reopeningSaved
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import com.otusfoss.mail.feature.compose.presentation.screens.SignatureEditorScreen
import com.otusfoss.mail.feature.compose.presentation.screens.SignaturesScreen
import com.otusfoss.mail.feature.compose.presentation.screens.TemplateEditorScreen
import com.otusfoss.mail.feature.compose.presentation.screens.TemplatesScreen
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDateTime

/**
 * A draft for the page's request, kept as the user left it while the activity is recreated; without
 * an account there is nothing to write from. A discarded draft offers Undo, which opens it again,
 * and its saved copy is deleted once the toast leaves; a discarded edit of a scheduled mail keeps
 * that mail and its send. The toasts can outlive this composition, so they open the draft through
 * [MailStates.requests].
 */
@Composable
internal fun ComposePage(
    page: MailPage.Compose,
    states: MailStates,
    onClose: () -> Unit,
) {
    // A link can open Write before the saved accounts are read, and there is nothing to write from until then.
    if (states.accounts.loading && states.accounts.accounts.isEmpty()) {
        return NavigationBackHandler(rememberNavigationEventState(NavigationEventInfo.None), onBackCompleted = onClose)
    }
    val compose = retain(page) { states.compose.draft(page.request) } ?: return LaunchedEffect(page) { onClose() }
    val resumed = page.request as? ComposeRequest.Resume
    val exits =
        remember(compose) {
            object : ComposeExits {
                override fun close() = onClose()

                override fun discarded(delete: () -> Unit) {
                    val undo =
                        UiAction("Undo") {
                            states.requests.pages.showLater { page.copy(request = compose.reopeningSaved()) }
                        }
                    // An edit of a scheduled mail saves nothing, and its stored copy is the scheduled
                    // mail itself, so discarding the edit leaves that mail and its send as they were.
                    val toast =
                        if (resumed?.held == null) {
                            ToastMessage("Draft discarded", undo, onClose = delete)
                        } else {
                            ToastMessage("Edit discarded", undo)
                        }
                    states.moveToasts.toasts.show(toast)
                    onClose()
                }

                override fun send(
                    draft: OutgoingDraft,
                    at: LocalDateTime?,
                ) {
                    val outgoing =
                        Outgoing(
                            draft,
                            compose.reopening(),
                            resumed?.sendAt,
                            filed = { states.list.refreshPages(keepReport = true) },
                        ) { states.requests.pages.show(page.copy(request = it)) }
                    states.compose.heldEdits.send(outgoing, at)
                    onClose()
                }
            }
        }
    // Android may end Mail soon after the user leaves it, before the delayed save runs. Pause comes about a
    // second before Stop, and the process's scope lets the save finish if the page closes meanwhile.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { states.work.launch { compose.withSaved() } }
    val behavior = states.behavior.behavior
    ComposeScreen(compose, behavior.actions, behavior.write.recentFrom, exits, states.templates) {
        states.list.reminders.choice
            .choose({ compose.stored?.key }, compose::withSaved)
    }
}

/** Signatures, templates, and their editors. */
@Composable
internal fun WritingPageContent(
    page: MailPage.WritingPage,
    states: MailStates,
    navigation: MailNavigation,
    onBack: () -> Unit,
) {
    when (page) {
        MailPage.Signatures -> SignaturesPage(states, navigation, onBack)
        is MailPage.SignatureEditor -> SignatureEditorPage(page, states, onBack)
        MailPage.Templates -> TemplatesPage(states, navigation, onBack)
        is MailPage.TemplateEditor -> TemplateEditorPage(page, states, onBack)
    }
}

/** Settings › Mail behavior › Signatures; tapping an address opens its signature. */
@Composable
private fun SignaturesPage(
    states: MailStates,
    navigation: MailNavigation,
    onBack: () -> Unit,
) {
    SignaturesScreen(
        states.compose.signatures,
        states.behavior.behavior.write.signatureInReplies,
        onInRepliesChange = { on -> states.behavior.updateWrite { it.copy(signatureInReplies = on) } },
        onBack = onBack,
    ) { navigation.go(MailPage.SignatureEditor(it.accountId, it.id)) }
}

/** One identity's signature, once the identities have loaded. */
@Composable
private fun SignatureEditorPage(
    page: MailPage.SignatureEditor,
    states: MailStates,
    onBack: () -> Unit,
) {
    val signatures = states.compose.signatures
    val key = SendIdentityKey(page.accountId, page.identityId)
    // A restored page can come up before the saved accounts, which the identities load for.
    val known = states.accounts.accounts.any { it.id == page.accountId }
    LaunchedEffect(page, known) { if (known && signatures.identity(key) == null) signatures.load() }
    val identity = signatures.identity(key) ?: return Subpage("Signature", onBack) {}
    val editor = remember(page) { SignatureEditorState(signatures, identity) }
    SignatureEditorScreen(signatures, editor, onBack) {
        states.moveToasts.toasts.show(ToastMessage("Signature copied"))
    }
}

/** Settings › Mail behavior › Templates; the plus and a template open the editor. */
@Composable
private fun TemplatesPage(
    states: MailStates,
    navigation: MailNavigation,
    onBack: () -> Unit,
) {
    TemplatesScreen(
        states.templates.templates,
        onBack = onBack,
        onAdd = { navigation.go(MailPage.TemplateEditor(newTemplateId())) },
    ) { navigation.go(MailPage.TemplateEditor(it.id)) }
}

/** One template, or a new one. Delete leaves at once and offers Undo in a toast. */
@Composable
private fun TemplateEditorPage(
    page: MailPage.TemplateEditor,
    states: MailStates,
    onBack: () -> Unit,
) {
    val templates = states.templates
    val editor =
        rememberSaveable(page, saver = TemplateEditorState.saver(templates, page.templateId)) {
            TemplateEditorState(templates, page.templateId)
        }
    TemplateEditorScreen(editor, onBack) { undo ->
        val restore =
            UiAction("Undo") {
                if (!undo()) states.moveToasts.toasts.show(ToastMessage(TEMPLATE_NOT_SAVED))
            }
        states.moveToasts.toasts.show(ToastMessage("Template deleted", restore))
        onBack()
    }
}
