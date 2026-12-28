package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapException
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EMAIL_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.ThreadObject
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.data.threadEmails
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.ConversationPages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.datetime.TimeZone

/**
 * Reads every email of a message's thread with the row properties (RFC 8621, sections 3 and 4.2),
 * so each becomes a page of the Read view. [LongThreads] keeps the emails of long threads for the
 * next open, saved on [saving]. Offline, it falls back to the thread and emails saved in [cache],
 * which may lack some of them, or hold too little of one for a page. A page trusts DMARC
 * results only from the server domain [sites] already knows for its login.
 */
class JmapConversationMessages(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val mailboxes: Mailboxes,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val sites: ServerSites = ServerSites { null },
    saving: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) : ConversationMessages {
    private val longThreads = LongThreads(cache, saving)

    override suspend fun load(message: MailMessage): ConversationPages? {
        val loginId = message.location.accountId
        // A supplied message has no server id, so it stands alone.
        val found =
            if (message.emailId.isEmpty()) ThreadMails(emptyList(), complete = true) else thread(message) ?: return null
        val folders = mailboxes.cached(loginId).associateBy { it.id }
        // Deleted and spam mail stay out of the pages, as in the list, unless the row itself is there.
        val hidden =
            folders.values
                .filter { it.isBin }
                .map { it.id }
                .toSet()
                .takeUnless { message.location.mailboxId in it }
                .orEmpty()

        val pages =
            found.emails
                .filter { !it.isDraft }
                .filterNot { it.boxes.isNotEmpty() && hidden.containsAll(it.boxes) }
                .sortedByDescending { it.received }
                .map { it.page(message, folders) }
                .ifEmpty { listOf(message.copy(conversation = null)) }
        return ConversationPages(pages, found.complete)
    }

    /** A thread's [emails], and whether they are the server's. */
    private class ThreadMails(
        val emails: List<EmailObject>,
        val complete: Boolean,
    )

    /** The thread from the server, or from the device when the server cannot be reached. */
    private suspend fun thread(message: MailMessage): ThreadMails? =
        try {
            connections
                .mailAccount(message.location.accountId)
                ?.let { ThreadMails(it.thread(message), complete = true) }
        } catch (expected: JmapException) {
            cached(message)
        } catch (expected: LoginStoreException) {
            null
        }

    private suspend fun MailAccount.thread(message: MailMessage): List<EmailObject> {
        val known = message.conversation?.let { longThreads.emailIds(login.id, it.threadId) }.orEmpty()
        return if (known.isEmpty()) {
            threadEmails(message.emailId, EMAIL_PROPERTIES)
        } else {
            longThreads.emails(this, message.emailId, known)
        }
    }

    /** The emails of the row's thread the device can show; null when it has none. */
    private suspend fun cached(message: MailMessage): ThreadMails? {
        val loginId = message.location.accountId
        val threadId = message.conversation?.threadId
        val ids =
            threadId
                ?.let { cache.objects(loginId, CacheKind.Thread, ThreadObject.serializer(), listOf(it))[it] }
                ?.emailIds
                .orEmpty()
        val rows = cache.objects(loginId, CacheKind.Email, EmailObject.serializer(), ids)
        val held = longThreads.offline(loginId, ids) + rows
        return ThreadMails(ids.mapNotNull(held::get), complete = false).takeIf { held.isNotEmpty() }
    }

    /**
     * This email as a page of [row]'s conversation. It stays in the row's listed mailbox when it is
     * in it, and otherwise names its own first mailbox, so Delete and Move act on where it is.
     */
    private fun EmailObject.page(
        row: MailMessage,
        folders: Map<String, MailFolder>,
    ): MailMessage {
        val listed = row.location.mailboxId.takeIf { it in boxes } ?: boxes.firstOrNull().orEmpty()
        val inRow = listed == row.location.mailboxId
        val mailbox = if (inRow) row.location.mailbox else folders[listed]?.mailboxName.orEmpty()
        val role = if (inRow) row.location.mailboxRole else folders[listed]?.role
        val place = row.location.copy(mailbox = mailbox, mailboxId = listed, mailboxRole = role)
        val page = toMessage(place, zone(), sites.known(row.location.accountId))
        // The list already found the row sender's photo; pages from the same address reuse it. Each
        // page keeps its own server's verdict, since another email can claim the same address.
        val sender =
            row.sender
                .copy(
                    avatar = row.sender.avatar.takeUnless { page.sender.failedCheck },
                    brandDomain = page.sender.brandDomain,
                    failedCheck = page.sender.failedCheck,
                ).takeIf { page.sender.address.equals(row.sender.address, ignoreCase = true) }
                ?: page.sender
        // Without them a reply reads them when it is stored.
        return page.copy(sender = sender, references = page.references.takeUnless { lacksReferences })
    }
}
