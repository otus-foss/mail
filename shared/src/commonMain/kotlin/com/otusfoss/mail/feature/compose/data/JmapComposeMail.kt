package com.otusfoss.mail.feature.compose.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.DeviceDrafts
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.core.messages.domain.DraftFollower
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import com.otusfoss.mail.feature.compose.domain.KeptPicture
import com.otusfoss.mail.feature.compose.domain.OutboxServer
import com.otusfoss.mail.feature.compose.domain.SavedDrafts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlin.time.Instant

/**
 * Saving and sending drafts of every login. [drafts], [sender], and [uploads] share what one leaves
 * for the others, so build them only together, here: copies whose save lost its answer, which the
 * next save or send destroys, signature images already uploaded, and the newest ids of a stored
 * draft's files. The first two find the Drafts folder in [mailboxes]. The mark a send gives the
 * message it answers goes through [changes], like every
 * other mark. Each saved copy gets its Message-ID from [newMessageId]. A draft the server cannot
 * be reached for waits in [waiting] on the device, and [wake] asks the platform to store it once
 * the network is back; [cache] keeps each login's identities, so Write knows them offline.
 * [follower] hears of each id a draft gets.
 */
class JmapComposeMail(
    connections: JmapConnections,
    mailboxes: Mailboxes,
    changes: EmailChangeQueue,
    cache: MailCache,
    waiting: DeviceStore<String, WaitingDraft>? = null,
    wake: (Instant) -> Unit = {},
    follower: DraftFollower = DraftFollower { _, _ -> },
    keptPicture: KeptPicture? = null,
    newMessageId: () -> String = ::draftMessageId,
    tidying: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val copies = DraftCopies(mailboxes, OriginalReferences(connections, cache), follower)
    val drafts: DeviceDrafts =
        DeviceDrafts(JmapDraftRepository(connections, copies, cache, newMessageId), waiting, wake, follower = follower)
    val sender: JmapDraftSender = JmapDraftSender(connections, copies, changes, tidying)
    val uploads: AttachmentUploads = JmapAttachmentUploads(connections, copies.files, keptPicture)

    /** What the outbox asks the server about the messages it sends. */
    val server: OutboxServer = OutboxServer(sender, JmapSendChecker(connections, changes), sender)
    val saved: SavedDrafts = DeviceSavedDrafts(drafts, JmapSavedDrafts(connections))
}

/**
 * What saving and sending share: the folders, the references of the messages replies answer, who
 * follows a draft's id, lost copies, uploaded signature images, and stored files.
 */
internal class DraftCopies(
    val mailboxes: Mailboxes,
    val references: OriginalReferences,
    val follower: DraftFollower = DraftFollower { _, _ -> },
) {
    val unanswered = UnansweredDrafts()
    val images = InlineImageUploads()
    val files = DraftFiles()

    /** The id of [account]'s Drafts folder; null when it has none. */
    suspend fun draftsFolder(account: MailAccount): String? =
        mailboxes
            .of(account)
            .firstOrNull { it.role == MailboxRole.Drafts }
            ?.id
}
