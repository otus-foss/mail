package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.AnsweredMessage
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.LocalDateTime

/**
 * A draft the compose page handed over for sending. [ready] gives it as it goes, once any save in
 * progress has ended, so it knows its saved copy. [atSend] is the draft before that save ends, for
 * keeping it at once; null when no save can be running. [answered] is the message it replies to or
 * forwards. [sent] tidies up once it went, while the app still runs.
 */
class OutgoingDraft(
    val ready: suspend () -> Draft,
    val answered: AnsweredMessage?,
    val sent: suspend () -> Unit,
    val atSend: Draft? = null,
)

/**
 * [draft] handed over while [saving] guards these copies: it goes with the copy its account has
 * then, and the copies in other accounts go once it was sent, when [onSent] hears its address.
 */
internal fun StoredCopies.handOver(
    draft: Draft,
    answered: AnsweredMessage?,
    saving: Mutex,
    onSent: (MailSender) -> Unit,
): OutgoingDraft {
    fun named() = draft.copy(emailId = idIn(draft.accountId))
    return OutgoingDraft(
        atSend = named(),
        ready = { saving.withLock { named() } },
        answered = answered,
        sent = {
            // A copy saved in another account before the From address changed has no use now.
            saving.withLock { discard(except = draft.accountId) }
            val from = draft.from
            if (from != null) onSent(from)
        },
    )
}

/**
 * A draft handed over for sending, and [open], which shows [reopen] for Undo. [open] returns once a
 * page has taken the draft, so a message leaves the outbox only then. What [reopen] says of the
 * reminder also goes with the send. [scheduledBefore] is the time
 * an edited scheduled mail had, and [filed] runs once a scheduled send is filed in Scheduled or back
 * in Drafts, so open lists can show it.
 */
internal class Outgoing(
    val draft: OutgoingDraft,
    val reopen: ComposeRequest.Resume,
    val scheduledBefore: LocalDateTime? = null,
    val filed: () -> Unit = {},
    val open: suspend (ComposeRequest) -> Unit,
)

/** This draft once the scheduled send it edits is canceled; that send's copy is the draft it replaces. */
internal fun Outgoing.released(): Outgoing = Outgoing(draft, reopen.copy(held = null), scheduledBefore, filed, open)

/**
 * [Outgoing.reopen] with the copy saved last. A save still running at Send may replace the copy
 * the request names, so Undo would open the older one and leave the newer in Drafts.
 */
internal suspend fun Outgoing.reopenSaved(): ComposeRequest.Resume =
    reopen.copy(draft = reopen.draft.copy(emailId = draft.ready().emailId))

/** The request that opens this draft again as it is, such as after Undo; it keeps the send it edits. */
fun ComposeState.reopening(): ComposeRequest.Resume {
    val resumed = request as? ComposeRequest.Resume
    return ComposeRequest.Resume(
        draft.withTyped(recipients).copy(signature = signature),
        resumed?.from ?: request,
        attachments.sourceFiles,
        sendAt,
        held = resumed?.held,
        replyWait = reminder.wait,
        fromChosen = fromChosen,
        typed = recipients.leftoverText(),
    )
}

/**
 * Whether this editor still brings files to the stored copy [request] opens. That copy then opens
 * in this editor, since a second one would save without the file, and this one with its older text.
 */
internal fun ComposeState.stillAttachesTo(request: ComposeRequest): Boolean {
    val opened = (request as? ComposeRequest.Resume)?.takeIf { it.asSaved }?.draft?.key
    return opened != null && attachments.busy && stored?.key == opened
}

/**
 * [reopening] once any save in progress has ended, so it opens the copy saved last and knows the
 * copies left in other accounts.
 */
suspend fun ComposeState.reopeningSaved(): ComposeRequest.Resume =
    saving.withLock { reopening().copy(copies = copies.all) }
