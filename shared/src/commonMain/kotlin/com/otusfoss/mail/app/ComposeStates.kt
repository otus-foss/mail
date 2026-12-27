package com.otusfoss.mail.app

import com.otusfoss.core.accounts.domain.ownAddresses
import com.otusfoss.core.accounts.presentation.AccountsState
import com.otusfoss.core.avatar.ui.presentation.OwnAvatarsState
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.mail.core.messages.data.AvatarAddressBook
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.HeldSend
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ReplyWait
import com.otusfoss.mail.core.messages.domain.accountId
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.compose.presentation.ComposeAccount
import com.otusfoss.mail.feature.compose.presentation.ComposeOrigin
import com.otusfoss.mail.feature.compose.presentation.ComposeServices
import com.otusfoss.mail.feature.compose.presentation.ComposeState
import com.otusfoss.mail.feature.compose.presentation.HeldEdits
import com.otusfoss.mail.feature.compose.presentation.KeptDraftToast
import com.otusfoss.mail.feature.compose.presentation.OutgoingMail
import com.otusfoss.mail.feature.compose.presentation.ScheduledChanges
import com.otusfoss.mail.feature.compose.presentation.SenderNamesState
import com.otusfoss.mail.feature.compose.presentation.key
import com.otusfoss.mail.feature.compose.presentation.reopeningSaved
import com.otusfoss.mail.feature.compose.presentation.stillAttachesTo
import com.otusfoss.mail.feature.compose.presentation.unsavedDraftToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.seconds

/**
 * Drafts from the user's [accounts], every address's signature, and the mail that is sending.
 * One per [MailStates].
 */
internal class ComposeStates(
    private val services: MailServices,
    scope: CoroutineScope,
    private val behavior: MailBehaviorState,
    private val accounts: AccountsState,
    private val ownAvatars: OwnAvatarsState,
    dates: () -> DateFormatter,
) {
    // The editors that may still bring a file to their draft, after their page closed too.
    private var editors = emptyList<ComposeState>()

    /**
     * A draft for [request] from the account it names, or else the first one; null without
     * accounts. Every account can send it. Reply all leaves out the account's sign-in and sending
     * addresses. Sending records the address it went from, which later drafts offer first. A saved
     * draft whose editor still uploads a file opens in that editor.
     */
    fun draft(request: ComposeRequest): ComposeState? {
        // The draft it offers may be the one opening, under another id, which must not open twice.
        if (request is ComposeRequest.Resume) services.moveToasts.toasts.dismiss(KeptDraftToast)
        return editors.firstOrNull { it.stillAttachesTo(request) } ?: newDraft(request)
    }

    private fun newDraft(request: ComposeRequest): ComposeState? {
        val all = accounts.accounts
        val account = all.firstOrNull { it.id == request.accountId } ?: all.firstOrNull() ?: return null
        return ComposeState(
            ComposeServices(
                services.drafts,
                AvatarAddressBook(services.addressBook, services.avatars, behavior::avatarOptions),
                services.scheduled,
                services.threads,
                services.uploads,
                services.pickers.attachmentFiles,
                services.reminders.kept,
            ),
            // The process's scope, so saves and a discarded copy's deletion outlive a recreated activity.
            services.work,
            request,
            ComposeOrigin(
                account.id,
                all.map { ComposeAccount(it.id, it.name) },
                account.ownAddresses,
                behavior.behavior.write.recentFrom,
                behavior.behavior.write.signatureInReplies,
                photoCleaning = { behavior.behavior.write.photoCleaning },
                ownAvatar = { accountId, address ->
                    all.firstOrNull { it.id == accountId }?.let { ownAvatars.avatar(it.own, address) }
                },
            ),
            onSent = { from -> behavior.updateWrite { it.sentFrom(from.address) } },
            onUnsaved = { kept -> offerUnsaved(this, stored?.key.takeIf { kept }) },
        ).also { editor -> editors = editors.filter { it.attachments.busy } + editor }
    }

    /**
     * Says that the closed [editor]'s draft was not saved. One the device [kept] opens as it is by
     * then, as from Drafts, since it may have changed since; else only the editor still holds it.
     */
    private fun offerUnsaved(
        editor: ComposeState,
        kept: MessageKey?,
    ) {
        val open: () -> Unit = {
            services.work.launch {
                val request = if (kept == null) editor.reopeningSaved() else savedRequest(kept)
                request?.let { services.requests.pages.show(MailPage.Compose(it)) }
            }
        }
        services.moveToasts.toasts.show(unsavedDraftToast(kept != null, open))
    }

    /**
     * The request that opens the saved draft [key] names, as its row in Drafts does; null after a
     * toast when it cannot be loaded, such as once it was sent or discarded.
     */
    suspend fun savedRequest(key: MessageKey): ComposeRequest.Resume? {
        // Rows carry only a preview, and a save of less than the copy has would replace it.
        val draft = services.savedDrafts.load(key.loginId, key.emailId, whole = false)
        if (draft == null) services.moveToasts.toasts.show(ToastMessage("Couldn't open draft"))
        return draft?.let { ComposeRequest.Resume(it, ComposeRequest.New(it.accountId), asSaved = true) }
    }

    /** Every address's signature, for Settings › Mail behavior › Signatures. */
    val signatures = services.kept.signatures { accounts.accounts.map { ComposeAccount(it.id, it.name) } }

    /** Every address's sender name, for Settings › Email accounts. */
    val senderNames =
        SenderNamesState(services.drafts, services.identities, services.moveToasts.toasts, scope) {
            accounts.accounts.map { it.id }
        }

    /** The draft [message], a saved copy, holds; [whole] keeps its text as it is instead of split for Write. */
    suspend fun savedDraft(
        message: MailMessage,
        whole: Boolean,
    ): Draft? = services.savedDrafts.load(message.location.accountId, message.emailId, whole)

    /** The send still waiting for [message]; null when none waits or the server cannot say. */
    suspend fun held(message: MailMessage): HeldSend? =
        services.scheduled.held(message.location.accountId, message.emailId)

    /** How long the waiting send [held] waits for a reply; null when it asked for no reminder. */
    suspend fun replyWait(held: HeldSend): ReplyWait? = services.outbox.reminders.replyWait(held.message)

    /**
     * What removing [accountId] would lose, for the question before it: the messages only this
     * device holds, which are those still to be sent and the drafts written offline.
     */
    suspend fun lostWithAccount(accountId: String): String? {
        val drafts =
            services.drafts.list
                .waiting(accountId)
                .count { !it.discarded }
        return lostMessages(services.outbox.unsentCount(accountId) + drafts)
    }

    /** Moves scheduled mail the server has sent to Sent, in every account, in the process's scope. */
    fun fileScheduled() {
        accounts.accounts.forEach { services.work.launch { services.scheduled.fileSent(it.id) } }
    }

    /**
     * Sends drafts after their page closes, with Undo and the outcome in a toast. It runs in the
     * process's scope, so a send outlives a recreated activity.
     */
    val outgoing =
        OutgoingMail(
            services.work,
            services.moveToasts.toasts,
            services.scheduled,
            services.outbox,
            dates,
        ) { behavior.behavior.write.undoSendSeconds.seconds.inWholeMilliseconds }

    /** Send for a draft, which first cancels the scheduled send it edits. */
    val heldEdits = HeldEdits(services.work, services.moveToasts.toasts, services.scheduled, services.drafts, outgoing)

    /** Send now and Cancel send for a message waiting in Scheduled, which first cancel its send. */
    val scheduledChanges = ScheduledChanges(services.work, services.moveToasts.toasts, services.scheduled, outgoing)
}

/** Says that [count] messages only on the device go with their account; null when there are none. */
internal fun lostMessages(count: Int): String? =
    when (count) {
        0 -> null
        1 -> "1 unsent message will be lost."
        else -> "$count unsent messages will be lost."
    }
