package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.DraftRepository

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

    /** The id of the copy in [accountId], which the next save there replaces. */
    fun idIn(accountId: String): String? = all.firstOrNull { it.accountId == accountId }?.emailId

    /** Takes [copy] as the newest, in place of the one its account had. */
    fun add(copy: Draft) {
        left = all.filter { it.accountId != copy.accountId }
        newest = copy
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
