package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.mail.compose.elements.RichText
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftFailure
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.messages.domain.Signature
import com.otusfoss.mail.core.messages.domain.answered
import com.otusfoss.mail.core.messages.domain.answeredOriginal
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.feature.compose.domain.startDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The draft [request] starts in the [origin] account, as the user edits it. Each change saves to the
 * Drafts folder [saveDelayMillis] after the last one, and [close] saves at once. Saves run one at a
 * time, and a started save finishes, so each save knows the copy it replaces. A failed save shows a
 * [notice] until the next one succeeds. [handOff] hands the draft over for sending and reports the
 * address it went from to [onSent]. [scope] outlives the page, so a save started on closing finishes.
 */
class ComposeState(
    services: ComposeServices,
    private val scope: CoroutineScope,
    val request: ComposeRequest,
    private val origin: ComposeOrigin,
    private val onSent: (MailSender) -> Unit = {},
    private val saveDelayMillis: Long = SAVE_DELAY_MILLIS,
) {
    private val drafts = services.drafts
    private val addressBook = services.addressBook
    private val scheduled = services.scheduled
    private val follower = services.follower
    val accounts: List<ComposeAccount> get() = origin.accounts

    private val start = request.startDraft(origin.accountId, origin.ownAddresses)

    /** What tells an edit: a resumed draft compares with how it began, so it still counts as written. */
    internal var unwritten = request.resumedStart(origin) ?: start

    var draft by mutableStateOf(start)
        internal set

    /** The body as the user formats it; [followBody] copies each change into [draft]. */
    val body = RichText(start.html.ifEmpty { start.body.plainHtml() })

    val focus = HeaderFocus()

    val recipients =
        ComposeRecipients(
            addressBook,
            scope,
            focus,
            accountId = { draft.accountId },
            people = { draft.recipients(it) },
            change = { field, people -> edit { it.withRecipients(field, people) } },
        )

    val attachments =
        ComposeAttachments(
            ComposeAttachmentServices(services.files, services.uploads, origin.photoCleaning),
            scope,
            body,
            accountId = { draft.accountId.takeIf { fromChosen || edited } },
            attachments = { draft.attachments },
            change = { files -> edit { it.copy(attachments = files(it.attachments)) } },
            initialSources = (request as? ComposeRequest.Resume)?.attachmentSources.orEmpty(),
        )

    /** The thread a reply or follow-up answers; null for a new message or a forward. */
    val thread: ReplyThread? =
        request.answeredOriginal?.let { original ->
            ReplyThread(original, services.threads, scope) { quote -> edit { it.copy(quote = quote) } }
        }

    /** Addresses every account may send from, in account order. */
    var identities by mutableStateOf<List<SendIdentity>>(emptyList())
        private set

    var notice by mutableStateOf<String?>(null)
        private set

    /** Whether the draft carries its identity's signature; the ⋯ menu turns it off for this draft. */
    var signatureOn by mutableStateOf(request.startsSigned(origin.signatureInReplies, emptyList()))
        private set

    /** How far ahead each account may schedule, in seconds, by account id. */
    private var delayLimits by mutableStateOf<Map<String, Long>>(emptyMap())

    /** When Send has the server send the draft, as chosen in Send later; null sends it now. */
    var sendAt by mutableStateOf((request as? ComposeRequest.Resume)?.sendAt)

    /** Whether and when the mail comes back without a reply, as chosen in Remind if no reply. */
    val reminder =
        DraftReminder((request as? ComposeRequest.Resume)?.replyWait, { sendAt }, origin.now)

    /** How far ahead the draft's account may schedule it, in seconds; 0 hides Schedule send. */
    val maxDelaySeconds: Long get() = delayLimits[draft.accountId] ?: 0L

    /** The signature the draft goes out with: its From address's, or a resumed copy's until that is known. */
    val signature: Signature
        get() = if (signatureOn) identities.signatureOf(draft.from) ?: request.resumedSignature else Signature()

    /**
     * Whether Send can run: the draft has an address to send from, someone to go to, no line of
     * people left unfinished, and its files uploaded.
     */
    val canSend: Boolean
        get() =
            draft.from != null &&
                draft.recipients.isNotEmpty() &&
                recipients.unfinished.isEmpty() &&
                draft.attachments.all { it.uploadedTo(draft.accountId) }

    /** Whether the user has written anything the draft did not start with. */
    val edited: Boolean
        get() = draft.withTyped(recipients).content() != unwritten.content()

    /** Held while a save runs, so a reopen or send waits for the copy it writes. */
    internal val saving = Mutex()
    private var pending: Job? = null

    private val copies =
        StoredCopies(drafts, { draft.attachments }, attachments.firstBlobs, start.takeIf { it.emailId != null })

    /** The copy saved last; null before the first save. */
    internal val stored: Draft? get() = copies.newest

    // Undo can resume unsaved content with the id of an older copy.
    private var savedHere = false

    /** Whether the draft is still its stored copy as opened, which needs no save. */
    private var asOpened = (request as? ComposeRequest.Resume)?.asSaved == true

    /** Whether the user picked the From address, now or before the draft was resumed. */
    private var fromChosen by mutableStateOf((request as? ComposeRequest.Resume)?.draft?.from != null)
    private var closed = false

    /** Nothing saves once set: the draft was discarded or sent, or it edits a send that still waits. */
    private var finished = (request as? ComposeRequest.Resume)?.held != null

    /**
     * Offers every account's identities and picks the one to send from, unless the one chosen is
     * still there. The thread and the people to suggest load meanwhile. Does nothing once they are
     * there, so a page shown again keeps its signature. A closed page takes only the first that come.
     */
    fun loadIdentities() {
        closed = false
        if (identities.isNotEmpty()) return
        thread?.load()
        scope.launch { delayLimits = accounts.loadEach { it to (scheduled?.maxDelaySeconds(it) ?: 0L) }.toMap() }
        scope.launch {
            drafts.identitiesOf(accounts).takeWhile { !closed || identities.isEmpty() }.collect { loaded ->
                val found = loaded.map(origin::withOwnAvatar)
                val chosen = identities.firstOrNull { it.sender == draft.from }
                if (identities.isEmpty()) signatureOn = request.startsSigned(origin.signatureInReplies, found)
                identities = found
                readdress(origin, found)
                if (draft.from == null || chosen != null) {
                    val identity = request.identityAmong(found, chosen, fromChosen, origin.recentFrom)
                    if (identity != null && identity.sender != draft.from) chooseFrom(identity, byUser = false)
                }
                launch { addressBook.prepare(draft.accountId) }
            }
        }
    }

    fun edit(change: (Draft) -> Draft) {
        draft = change(draft)
        scheduleSave()
    }

    /**
     * Sends from [identity]. One of another account moves the draft there: the next save stores it in
     * that account's Drafts before the copy in the old one is deleted. The files of a forward go along
     * once the user picked it ([byUser]) or edits the draft.
     */
    fun chooseFrom(
        identity: SendIdentity,
        byUser: Boolean = true,
    ) {
        if (byUser) fromChosen = true
        val kept = copies.idIn(identity.accountId)
        edit { it.copy(from = identity.sender, accountId = identity.accountId, emailId = kept) }
    }

    fun showSignature(on: Boolean) {
        signatureOn = on
        scheduleSave()
    }

    /** Saves what is new and hands the stored copy to [use] before a later save can replace it. */
    suspend fun withSaved(use: (suspend (MessageKey) -> Unit)? = null) {
        saving.withLock {
            if (!store()) return
            val copy = stored?.key ?: return
            if (use != null) drafts.withCurrentId(copy.loginId, copy.emailId) { use(copy.copy(emailId = it)) }
        }
    }

    /** Saves what is new without waiting; for leaving the page. */
    fun close() {
        closed = true
        pending?.cancel()
        scope.launch { withSaved() }
    }

    /**
     * Stops saving and keeps the stored copy, so Undo can open the draft again. Returns what deletes
     * that copy, after any save in progress, once Undo has passed.
     */
    fun discard(): () -> Unit {
        attachments.stop()
        finished = true
        pending?.cancel()
        return { scope.launch { saving.withLock { copies.discard() } } }
    }

    /**
     * Stops saving and hands the draft over for sending. Its [OutgoingDraft.ready] waits for any
     * save in progress, so the draft knows its saved copy. Null when the draft has no From address
     * or no recipient, or a line holds text that is not an address. Typed addresses become
     * recipients first.
     */
    fun handOff(): OutgoingDraft? {
        if (!recipients.finish() || !canSend) return null
        finished = true
        pending?.cancel()
        val outgoing = draft.copy(signature = signature)
        return OutgoingDraft(
            ready = { saving.withLock { outgoing.copy(emailId = copies.idIn(outgoing.accountId)) } },
            answered = request.answered(outgoing.accountId),
            sent = {
                // A copy saved in another account before the From address changed has no use now.
                saving.withLock { copies.discard(except = outgoing.accountId) }
                val from = outgoing.from
                if (from != null) onSent(from)
            },
        )
    }

    private fun scheduleSave() {
        asOpened = false
        pending?.cancel()
        pending =
            scope.launch {
                delay(saveDelayMillis)
                // A later change, close, or discard cancels only the wait. The server may already hold
                // the new copy, so a started save finishes and keeps its id for the next one to replace.
                withContext(NonCancellable) { withSaved() }
            }
    }

    /** Saves what is new, while [saving] is held. False when the save failed. */
    private suspend fun store(): Boolean {
        // Taken before the lookup suspends, so the copy to replace and the text are of one account.
        val written = draft.withTyped(recipients).copy(signature = signature)
        val current = written.copy(emailId = copies.replacedIn(written.accountId))
        val unchanged =
            if (stored == null) {
                !edited
            } else {
                savedHere && current.copy(emailId = null) == stored?.copy(emailId = null)
            }
        if (finished || unchanged || asOpened) return true
        val result = drafts.save(current)
        result.fold(
            onSuccess = { id ->
                val previous = stored
                copies.add(current.copy(emailId = id))
                savedHere = true
                // The user may have moved the draft to another account while it saved.
                if (draft.accountId == current.accountId) draft = draft.copy(emailId = id)
                val unuploaded = current.attachments.any { !it.uploadedTo(current.accountId) }
                notice = waitingDraftNotice(unuploaded).takeIf { isDeviceDraftId(id) }
                val movedFrom = previous?.takeIf { it.accountId != current.accountId }?.key
                if (movedFrom != null) follower.moved(movedFrom, MessageKey(current.accountId, id))
                copies.discardLeft()
            },
            onFailure = {
                val failure = it.draftFailure
                notice = failure.notice
                // Nobody reads the notice of a closed page, so the device keeps what was written.
                val lost = closed && !finished && failure is DraftFailure.Mail
                if (lost && copies.keep(current)) savedHere = false
            },
        )
        return result.isSuccess
    }
}

private const val SAVE_DELAY_MILLIS = 2_000L
