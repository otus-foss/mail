package com.otusfoss.mail.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.retain.retain
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.SendIdentityKey
import com.otusfoss.mail.feature.compose.presentation.ComposeExits
import com.otusfoss.mail.feature.compose.presentation.Outgoing
import com.otusfoss.mail.feature.compose.presentation.OutgoingDraft
import com.otusfoss.mail.feature.compose.presentation.SignatureEditorState
import com.otusfoss.mail.feature.compose.presentation.key
import com.otusfoss.mail.feature.compose.presentation.reopening
import com.otusfoss.mail.feature.compose.presentation.reopeningSaved
import com.otusfoss.mail.feature.compose.presentation.screens.ComposeScreen
import com.otusfoss.mail.feature.compose.presentation.screens.SignatureEditorScreen
import com.otusfoss.mail.feature.compose.presentation.screens.SignaturesScreen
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
    val behavior = states.behavior.behavior
    ComposeScreen(compose, behavior.actions, behavior.write.recentFrom, exits) {
        states.list.reminders.choice
            .choose({ compose.stored?.key }, compose::withSaved)
    }
}

/** Settings › Mail behavior › Signatures; tapping an address opens its signature. */
@Composable
internal fun SignaturesPage(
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
internal fun SignatureEditorPage(
    page: MailPage.SignatureEditor,
    states: MailStates,
    onBack: () -> Unit,
) {
    val signatures = states.compose.signatures
    val key = SendIdentityKey(page.accountId, page.identityId)
    LaunchedEffect(page) { if (signatures.identity(key) == null) signatures.load() }
    val identity = signatures.identity(key) ?: return
    val editor = remember(page) { SignatureEditorState(signatures, identity) }
    SignatureEditorScreen(signatures, editor, onBack) {
        states.moveToasts.toasts.show(ToastMessage("Signature copied"))
    }
}
