package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.text.escapeHtml

/** What names the draft's stored copy; null before its first save. */
internal val Draft.key: MessageKey? get() = emailId?.let { MessageKey(accountId, it) }

internal suspend fun Draft.discardCopy(drafts: DraftRepository) {
    val savedId = emailId ?: return
    drafts.discard(accountId, savedId)
}

/**
 * What the user wrote, without the sending identity, the account, where that account holds the
 * files, the stored copy's id, or the signature, which follows the identity.
 */
internal fun Draft.content(): Draft =
    copy(
        from = null,
        accountId = "",
        emailId = null,
        signature = Signature(),
        attachments = attachments.map { it.copy(blob = null) },
    )

/** Plain text as paragraphs, for a body that starts without formatting. */
internal fun String.plainHtml(): String =
    if (isEmpty()) {
        ""
    } else {
        lines().joinToString("") { "<p>" + it.escapeHtml() + "</p>" }
    }
