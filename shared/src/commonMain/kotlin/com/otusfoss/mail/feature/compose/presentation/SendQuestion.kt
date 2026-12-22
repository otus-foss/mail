package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.feature.compose.domain.missingAttachmentMention

/** Something the draft seems to miss, which Write asks about before it sends. */
internal sealed interface SendQuestion {
    data object MissingSubject : SendQuestion

    /** The draft has no file, though the user wrote [mention], such as "see attached". */
    data class MissingAttachment(
        val mention: String,
    ) : SendQuestion
}

/** What to ask about the draft as it is now, in order; empty when it can go. */
internal fun ComposeState.sendQuestions(): List<SendQuestion> =
    listOfNotNull(
        SendQuestion.MissingSubject.takeIf { draft.subject.isBlank() },
        draft.missingAttachmentMention()?.let(SendQuestion::MissingAttachment),
    )
