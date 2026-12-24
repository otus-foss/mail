package com.otusfoss.mail.core.reminders.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.DELIVERY_PROPERTIES
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.mailbox.inBin
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.data.toSender
import com.otusfoss.mail.core.messages.domain.WaitingDraft
import com.otusfoss.mail.core.messages.domain.WaitingDraftList
import com.otusfoss.mail.core.messages.domain.displayLine
import com.otusfoss.mail.core.messages.domain.displayText
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.reminders.domain.MailLookup
import com.otusfoss.mail.core.reminders.domain.RemindedMail
import com.otusfoss.mail.core.reminders.domain.RemindedMails
import com.otusfoss.mail.core.reminders.domain.Reminder

/**
 * Looks a reminder's mail up on the server, since another device may have deleted it, and in
 * [cache] when the server does not answer. A draft the server does not have yet is in [drafts].
 */
internal class JmapRemindedMails(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val mailboxes: Mailboxes,
    private val drafts: WaitingDraftList,
) : RemindedMails {
    override suspend fun find(reminder: Reminder): MailLookup =
        if (isDeviceDraftId(reminder.emailId)) {
            drafts
                .waiting(reminder.loginId)
                .firstOrNull { it.id == reminder.emailId && !it.discarded }
                ?.let { MailLookup.Found(it.reminded()) } ?: MailLookup.Gone
        } else {
            connections.withMailAccount(reminder.loginId) { onServer(it, reminder) } ?: onDevice(reminder)
        }

    private suspend fun onServer(
        account: MailAccount,
        reminder: Reminder,
    ): MailLookup {
        lateinit var emails: JmapCall<GetResult<EmailObject>>
        val (folders, response) =
            mailboxes.send(account) {
                emails = call(GetMethod(EmailType, account.id, JmapIds.Of(listOf(reminder.emailId)), PROPERTIES))
            }
        val email = response[emails].list.firstOrNull() ?: return MailLookup.Gone
        return email.lookup(reminder, folders, email.alertRecipients, account.mayUse(JmapCapability.SUBMISSION))
    }

    private suspend fun onDevice(reminder: Reminder): MailLookup =
        try {
            cache
                .objects(reminder.loginId, CacheKind.Email, EmailObject.serializer(), listOf(reminder.emailId))
                .values
                .firstOrNull()
                // The cached row does not say where the mail was delivered, so its recipients are not all known.
                ?.lookup(reminder, mailboxes.cached(reminder.loginId), recipients = null, canSend = false)
                ?: MailLookup.Unknown
        } catch (expected: CacheStorageException) {
            MailLookup.Unknown
        }

    private companion object {
        val PROPERTIES =
            listOf("id", "threadId", "mailboxIds", "keywords", "from", "to", "cc", "subject", "preview", "receivedAt") +
                DELIVERY_PROPERTIES
    }
}

private fun EmailObject.lookup(
    reminder: Reminder,
    folders: List<MailFolder>,
    recipients: List<String>?,
    canSend: Boolean,
): MailLookup {
    val holding = folders.filter { it.id in boxes }
    // Sending a draft keeps its id (RFC 8621, section 7.5), so only its keyword or its folder tells that it went.
    val sent = reminder.draft && (!isDraft || holding.any { it.role == MailboxRole.Scheduled })
    val filedAway = holding.isNotEmpty() && holding.all { it.inBin(folders) }
    return if (sent || filedAway) {
        MailLookup.Gone
    } else {
        MailLookup.Found(
            RemindedMail(
                from?.firstOrNull()?.toSender(reminder.loginId),
                subject.orEmpty().displayLine(),
                preview.displayText(),
                recipients,
                inInbox = holding.any { it.role == MailboxRole.Inbox },
                mailboxRoles = folders.mapNotNull { it.role }.toSet(),
                canSend,
                threadId,
            ),
        )
    }
}

private fun WaitingDraft.reminded(): RemindedMail =
    RemindedMail(
        draft.from,
        draft.subject.displayLine(),
        draft.body.displayText(),
        (draft.to + draft.cc).map { it.address },
        inInbox = false,
    )
