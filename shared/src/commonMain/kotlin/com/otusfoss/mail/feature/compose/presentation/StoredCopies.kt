package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId

/**
 * The stored copies of a draft: the [newest], which starts as [opened], and those in accounts the
 * draft has left. A server may name a file by the copy it is in, as Stalwart does, so a copy left
 * behind stays until none of [attachments] comes from its account.
 */
internal class StoredCopies(
    private val drafts: DraftRepository,
    private val attachments: () -> List<DraftAttachment>,
    private val firstBlobs: FirstBlobs,
    opened: Draft?,
) {
    /** The copy saved last; null before the first save. */
    var newest by mutableStateOf(opened)
        private set

    private var left = emptyList<Draft>()

    private val all: List<Draft> get() = left + listOfNotNull(newest)

    /** The id of the copy in [accountId], which a send there replaces. */
    fun idIn(accountId: String): String? = all.firstOrNull { it.accountId == accountId }?.emailId

    /**
     * The id of the copy a save in [accountId] replaces; null without one, and when another client
     * sent the copy the draft left there, which keeps its id. A device id is looked up as it is saved.
     */
    suspend fun replacedIn(accountId: String): String? {
        val id = idIn(accountId)?.takeUnless(::isDeviceDraftId)
        val wasLeft = newest?.accountId != accountId
        val sent = id != null && wasLeft && drafts.isDraft(accountId, id).getOrNull() == false
        return if (sent) null else idIn(accountId)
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

    /** Deletes the copies left in other accounts, except those a file of the draft still comes from. */
    suspend fun discardLeft() {
        val (needed, spent) = left.partition { copy -> attachments().any { it.uploadedTo(copy.accountId) } }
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
