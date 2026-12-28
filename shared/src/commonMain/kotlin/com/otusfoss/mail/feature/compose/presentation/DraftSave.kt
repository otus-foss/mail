package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftFailure

/**
 * Says why saving [copy] failed. Nobody reads the notice of a closed page, so the device keeps what was
 * written where the lists can show it, and [ComposeState.onUnsaved] says once what became of it.
 */
internal suspend fun ComposeState.saveFailed(
    copy: Draft,
    failure: DraftFailure,
) {
    notice = failure.notice
    if (!closed || finished) return
    // No list shows a draft of an account without a Drafts folder, so the device does not keep it.
    val kept = failure is DraftFailure.Mail
    if (kept) {
        if (!copies.keep(copy)) return
        savedHere = false
    }
    if (!warned) onUnsaved(this, kept)
    warned = true
}
