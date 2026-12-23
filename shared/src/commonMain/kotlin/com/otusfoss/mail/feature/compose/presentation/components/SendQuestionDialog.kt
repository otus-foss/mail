package com.otusfoss.mail.feature.compose.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.overlays.components.ConfirmDialog
import com.otusfoss.mail.feature.compose.presentation.SendQuestion

/**
 * Asks [question] before sending. [onSend] goes on without what is missing. [onAddSubject] takes
 * the user to the subject. [onAttach] lets them pick the file, and is null where the platform has
 * no picker. [onDismiss] closes the dialog, also before any of them runs.
 */
@Composable
internal fun SendQuestionDialog(
    question: SendQuestion,
    onSend: () -> Unit,
    onAddSubject: () -> Unit,
    onAttach: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    when (question) {
        SendQuestion.MissingSubject -> MissingSubjectDialog(onSend, onAddSubject, onDismiss)
        is SendQuestion.MissingAttachment -> MissingAttachmentDialog(question.mention, onSend, onAttach, onDismiss)
    }
}

@Composable
private fun MissingSubjectDialog(
    onSend: () -> Unit,
    onAddSubject: () -> Unit,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        "Send without a subject?",
        "The message goes out with an empty subject line.",
        "Send",
        onConfirm = onSend,
        onDismiss = onDismiss,
        alternative = UiAction("Add subject", onClick = onAddSubject),
    )
}

@Composable
private fun MissingAttachmentDialog(
    mention: String,
    onSend: () -> Unit,
    onAttach: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    ConfirmDialog(
        "Send without an attachment?",
        "You wrote “$mention”, but no file is attached.",
        if (onAttach == null) SEND_ANYWAY else "Attach file",
        onConfirm = onAttach ?: onSend,
        onDismiss = onDismiss,
        alternative = UiAction(SEND_ANYWAY, onClick = onSend).takeIf { onAttach != null },
    )
}

private const val SEND_ANYWAY = "Send anyway"
