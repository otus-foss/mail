package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.isAnswered
import com.otusfoss.mail.core.mail.isAutomatic
import com.otusfoss.mail.core.mail.isDraft
import com.otusfoss.mail.core.mail.isFlagged
import com.otusfoss.mail.core.mail.isSeen
import com.otusfoss.mail.core.mail.receivedTime
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.FiledEmail
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFlag
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.ReplyState
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.domain.UnreadReply
import com.otusfoss.mail.core.messages.domain.lastReceived
import com.otusfoss.mail.core.messages.domain.threadKey
import kotlinx.datetime.TimeZone

/**
 * This message as the row of its conversation in [mailboxId]. [message] is the mapped [row] email,
 * the newest of the thread in that mailbox, as `Email/query` with `collapseThreads` returns it.
 * [thread] holds the thread's emails; it may lack some, or be empty when the server sent none, and
 * then the row stands for its own email. The read and flag marks and the mailboxes cover the whole
 * conversation, so marking and moving the row act on what it shows. A list across several mailboxes
 * has one row for the thread, so the emails in the other ones, [alsoListed], are listed with it.
 */
internal fun MailMessage.inConversation(
    row: EmailObject,
    thread: List<EmailObject>,
    mailboxId: String,
    view: ThreadView,
    zone: TimeZone,
    alsoListed: List<MailFolder> = emptyList(),
): MailMessage {
    // The row's own copy comes first: it has every row property, a thread member's copy fewer.
    val newestFirst = (listOf(row) + thread).distinctBy { it.id }.sortedByDescending { it.received }
    // The row's own mailbox comes first, so an email in several of them is listed where the row is.
    val roles = mapOf(mailboxId to location.mailboxRole) + alsoListed.associate { it.id to it.role }
    val listed = listOf(row) + newestFirst.filter { it.id != row.id && it.boxes.any(roles::containsKey) }
    val listedIds = listed.map { it.id }.toSet()
    val counted = newestFirst.filter { view.counts(it) || it.id in listedIds }
    val last = counted.first()
    val conversation =
        MailConversation(
            threadId = row.threadId.ifEmpty { row.id },
            messageCount = counted.size,
            last =
                ThreadEmail(
                    last.from?.firstOrNull().toSender(location.accountId),
                    last.to.orEmpty().map { it.toSender(location.accountId) },
                    receivedAt(last.receivedTime, zone),
                ),
            senders =
                counted
                    .flatMap { it.from.orEmpty() }
                    .map { it.toSender(location.accountId) }
                    .filter { it.address.isNotBlank() }
                    .distinctBy { EmailAddressKey(it.address) },
            answered = counted.any { it.isAnswered },
            invite = counted.any { it.hasInvite },
            members = listed.map { it.listedIn(roles, mailboxId) },
            emails =
                newestFirst.mapNotNull { email ->
                    email.received?.let { FiledEmail(email.id, email.boxes, it) }
                },
            exchanged = counted.any(view::isSent) && counted.any { !view.isSent(it) },
            reply =
                ReplyState(
                    lastFromMe = view.isMine(last),
                    participated = counted.any(view::isMine),
                    lastToMe = view.isToMe(last),
                    lastIsList = last.fromList,
                ),
            unreadReply =
                view.unreadReply(counted, listedIds)?.let {
                    UnreadReply(it.from?.firstOrNull().toSender(location.accountId), it.receivedTime)
                },
        )
    return copy(
        conversation = conversation,
        attributes =
            attributes.copy(
                unread = listed.any { !it.isSeen },
                flagged = counted.any { it.isFlagged },
                hasAttachment = counted.any { it.hasFile },
            ),
        location = location.copy(mailboxIds = newestFirst.flatMap { it.boxes }.toSet()),
    )
}

/**
 * The email [UnreadReply] describes, among [newestFirst], in one of the [listed] mailboxes.
 * Automatic mail, such as an out-of-office note or a delivery report, and newsletters are not
 * replies, and the user's own automatic mail does not answer one.
 */
private fun ThreadView.unreadReply(
    newestFirst: List<EmailObject>,
    listed: Set<String>,
): EmailObject? {
    val written = newestFirst.filterNot { it.isDraft }
    val sinceTheUser = written.takeWhile { !isMine(it) || it.isAutomatic }
    if (sinceTheUser.size == written.size) return null
    return sinceTheUser.firstOrNull {
        it.id in listed && !isMine(it) && !it.isAutomatic && !it.fromList && !it.isSeen && !it.isAnswered
    }
}

/** This email as listed in the first of the mailboxes in [roles] that holds it, or in the row's [own]. */
private fun EmailObject.listedIn(
    roles: Map<String, MailboxRole?>,
    own: String,
): ThreadMember {
    val mailboxId = roles.keys.firstOrNull { it in boxes } ?: own
    return ThreadMember(id, boxes, mailboxId, flags, roles[mailboxId])
}

/** The marks this email has, which [ThreadMember.flags] keeps. */
private val EmailObject.flags: Set<MessageFlag>
    get() = setOfNotNull(MessageFlag.Read.takeIf { isSeen }, MessageFlag.Flagged.takeIf { isFlagged })

/**
 * One row per thread, newest conversation first. Each mailbox of a list lists its own row of a
 * thread, so rows of one thread merge: the newest row email stays, with every listed member, every
 * email, and the marks and mailboxes of all of them. Rows of the same age keep their order, so a message in two
 * mailboxes stays under the first. A row of a folder that lists each email apart stays apart.
 */
internal fun List<MailMessage>.mergedByThread(): List<MailMessage> =
    groupBy { it.threadKey }
        .values
        .map { rows -> rows.reduce(::merge) }
        .sortedByDescending { it.lastReceived.sortKey }

private fun merge(
    first: MailMessage,
    second: MailMessage,
): MailMessage {
    val (kept, other) = if (second.received.sortKey > first.received.sortKey) second to first else first to second
    val conversation = kept.conversation ?: return kept
    val members = (conversation.members + other.conversation?.members.orEmpty()).distinctBy { it.emailId }
    val emails =
        (conversation.emails + other.conversation?.emails.orEmpty())
            .distinctBy { it.emailId }
            .sortedByDescending { it.arrived }
    val latest = latest(conversation, other.conversation)
    return kept.copy(
        conversation =
            conversation.copy(
                members = members,
                emails = emails,
                exchanged = conversation.exchanged || other.conversation?.exchanged == true,
                invite = conversation.invite || other.conversation?.invite == true,
                unreadReply =
                    listOfNotNull(conversation.unreadReply, other.conversation?.unreadReply).maxByOrNull { it.arrived },
                last = latest.last,
                reply =
                    latest.reply.copy(
                        participated =
                            conversation.reply.participated || other.conversation?.reply?.participated == true,
                    ),
            ),
        attributes =
            kept.attributes.copy(
                unread = kept.attributes.unread || other.attributes.unread,
                flagged = kept.attributes.flagged || other.attributes.flagged,
                hasAttachment = kept.attributes.hasAttachment || other.attributes.hasAttachment,
            ),
        location = kept.location.copy(mailboxIds = kept.location.mailboxIds + other.location.mailboxIds),
    )
}

/**
 * Whichever row saw the newer last email, which gives the merged row its last email and reply
 * facts together. Rows of one thread from different mailboxes count the same emails, unless one
 * mailbox shows mail the other leaves out.
 */
private fun latest(
    kept: MailConversation,
    other: MailConversation?,
): MailConversation = other?.takeIf { it.last.received.sortKey > kept.last.received.sortKey } ?: kept

private val ReceivedAt.sortKey: String
    get() = "${date}T$time"

internal val EmailObject.boxes: Set<String>
    get() = mailboxIds.filterValues { it }.keys
