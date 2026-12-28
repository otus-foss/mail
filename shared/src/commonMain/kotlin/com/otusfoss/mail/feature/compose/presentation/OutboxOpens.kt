package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.compose.domain.OutboxEntry
import com.otusfoss.mail.feature.compose.domain.holdsUntil
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/**
 * What opens a message the outbox kept, as a new one with the choices it had at [now]. A scheduled
 * time still ahead stays, so Send does not send it at once.
 */
internal fun OutboxEntry.reopen(now: Instant) =
    ComposeRequest.Resume(
        draft.copy(messageId = null),
        ComposeRequest.New(draft.accountId),
        sendAt = sendAt?.takeIf { holdsUntil(it, now) }?.toLocalDateTime(TimeZone.currentSystemDefault()),
        replyWait = replyWait,
    )

/**
 * Opens message [id] as [request] and takes it out of the outbox. The device keeps it as a draft
 * first, since the page saves only after an edit or once it is left.
 */
internal suspend fun MailOutbox.openKept(
    id: String,
    request: ComposeRequest.Resume,
    open: suspend (ComposeRequest) -> Unit,
) {
    val kept = drafts.keep(request.draft)
    open(if (kept == null) request else request.copy(draft = request.draft.copy(emailId = kept)))
    drop(id)
}
