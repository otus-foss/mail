package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId

/**
 * The stored copies of a draft, which start as [opened] with the newest last: the [newest], and those
 * in accounts the draft has left. A server may name a file by the copy it is in, as Stalwart does, so
 * a copy left behind stays until no file of the draft or of the newest copy comes from its account.
 */
internal class StoredCopies(
    private val drafts: DraftRepository,
    private val attachments: () -> List<DraftAttachment>,
    private val firstBlobs: FirstBlobs,
    opened: List<Draft>,
) {
    /** The copy saved last; null before the first save. */
    var newest by mutableStateOf(opened.lastOrNull())
        private set

    private var left = opened.dropLast(1)

    val all: List<Draft> get() = left + listOfNotNull(newest)

    /** The id of the copy in [accountId], which a send there replaces. */
    fun idIn(accountId: String): String? = all.firstOrNull { it.accountId == accountId }?.emailId

    /**
     * The id of the copy a save in [accountId] replaces; null without one, and for a copy the draft
     * left there unless the server says it is still a draft, since another client may have sent it,
     * which keeps its id. A device id is looked up as it is saved.
     */
    suspend fun replacedIn(accountId: String): String? {
        val id = idIn(accountId)?.takeUnless(::isDeviceDraftId)
        val wasLeft = newest?.accountId != accountId
        val unsure = id != null && wasLeft && drafts.isDraft(accountId, id).getOrNull() != true
        return if (unsure) null else idIn(accountId)
    }

    /** Takes [copy] as the newest, in place of the one its account had. */
    fun add(copy: Draft) {
        left = all.filter { it.accountId != copy.accountId }
        newest = copy
    }

    /** Keeps [copy] on the device and takes it as the newest; false where nothing can keep it. */
    suspend fun keep(copy: Draft): Boolean {
        val id = drafts.keep(copy) ?: return false
        add(copy.copy(emailId = id))
        return true
    }

    /**
     * Deletes the copies left in other accounts, except those a file still comes from. The newest copy
     * counts too: an upload that ended while it saved is not in it yet.
     */
    suspend fun discardLeft() {
        val files = attachments() + newest?.attachments.orEmpty()
        val (needed, spent) = left.partition { copy -> files.any { it.uploadedTo(copy.accountId) } }
        left = needed
        // Before the first deletion, since the draft can move back while it runs.
        spent.forEach { firstBlobs.forget(it.accountId) }
        spent.forEach { it.discardCopy(drafts) }
    }

    /** Deletes every copy but the one in the account [except]. */
    suspend fun discard(except: String? = null) {
        all.filter { it.accountId != except }.forEach { it.discardCopy(drafts) }
    }
}

/** The copies a draft of this request starts with: those Undo of a discard carried, else the [start] it opens. */
internal fun ComposeRequest.storedCopies(start: Draft): List<Draft> =
    (this as? ComposeRequest.Resume)?.copies.orEmpty().ifEmpty { listOfNotNull(start.takeIf { it.emailId != null }) }
