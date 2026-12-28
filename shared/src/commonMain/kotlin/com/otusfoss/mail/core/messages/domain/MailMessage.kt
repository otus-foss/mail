package com.otusfoss.mail.core.messages.domain

import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.shownName
import com.otusfoss.mail.core.categories.domain.CategoryVerdict
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.MailboxRole
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.time.Instant

/** Portable, supplied message data. No account connection or persistence is implied. */
data class MailMessage(
    val id: String,
    val sender: MailSender,
    val subject: String,
    val body: String,
    val received: ReceivedAt,
    val location: MailLocation,
    val attributes: MailAttributes = MailAttributes(),
    /** The server's Email id; [id] adds the account so ids from different accounts never collide. */
    val emailId: String = "",
    /** Other folders the message is in, shown on its row; the app adds them once folders load. */
    val labels: List<RowFolder> = emptyList(),
    val to: List<MailSender> = emptyList(),
    val cc: List<MailSender> = emptyList(),
    /** Only on mail the user sent: received mail carries no Bcc header. */
    val bcc: List<MailSender> = emptyList(),
    val replyTo: List<MailSender> = emptyList(),
    /** How the mail reached the user besides its To and Cc, such as through an alias. */
    val delivery: Delivery = Delivery(),
    /** RFC 5322 Message-ID and References values, which keep a reply in its thread. Null references were not read. */
    val messageIds: List<String> = emptyList(),
    val references: List<String>? = emptyList(),
    /**
     * Whether [body] is only the start of the message, because the server sent no more of it. A cut
     * that more text follows is marked inside [body] instead.
     */
    val bodyTruncated: Boolean = false,
    /** The server's short plain-text preview of the message. The list loads it in place of the full body. */
    val preview: String = "",
    /** A mailing list sent it, by its `List-Id`; such mail never carries a sign-in code. */
    val hasListId: Boolean = false,
    /** The thread this row stands for; null for supplied messages, which list one by one. */
    val conversation: MailConversation? = null,
    /** The Inbox category the device sorted the row's email into, with why; null when it has not. */
    val category: CategoryVerdict? = null,
    /** Where a list places the row instead of by its newest email; null for a row in its own place. */
    val placedBy: RowPlacement? = null,
    /** Why the mail came back, which the row's second line says until it is opened; null for any other mail. */
    val returnedLine: String? = null,
    /**
     * The moment the message arrived, which counting from it needs: [received] is the clock time in
     * the zone the list was loaded in. Null for supplied messages.
     */
    val arrived: Instant? = null,
    /**
     * Who has not replied to this mail, which came back for it: the row shows their avatar, and
     * [returnedLine] names them in place of the row's people. Null for any other mail.
     */
    val awaited: MailSender? = null,
) {
    /** Source rows stay separate in the feed so a later match cannot widen a pending action. */
    internal val sourceRowIds: List<String> get() = shipmentPages.map { it.id }.ifEmpty { listOf(id) }

    internal val shipmentPages: List<MailMessage> get() = conversation?.shipmentPages.orEmpty()
}

/** Whose avatar the row shows: the sender's, or that of the person who has not replied. */
val MailMessage.pictured: MailSender
    get() = awaited ?: sender

/** The rows this one stands for: each email of a parcel, or the row itself. */
internal val MailMessage.shownEmails: List<MailMessage>
    get() = shipmentPages.ifEmpty { listOf(this) }

/**
 * When the conversation's newest email arrived, a reply the user just sent among them. It dates and
 * sorts the row, so a reply moves the conversation to the top.
 */
internal val MailMessage.lastReceived: ReceivedAt
    get() = conversation?.last?.received ?: received

/**
 * What this row stands for among the rows of every account: its conversation, or its own email in a
 * folder that lists each email apart. Two rows of one conversation share it.
 */
internal val MailMessage.threadKey: String
    get() {
        val thread = conversation?.threadId?.takeIf { location.mailboxRole?.listsConversations != false }
        return if (thread == null) "email:$id" else "${location.accountId}/$thread"
    }

/**
 * A row's place in a list by the time [at] instead of by when its newest email arrived. An [upcoming]
 * row is listed before all others, the soonest first, as on the Reminders page. A [dated] row is
 * there for a date its mail names, so it still shows when it arrived. A row that [shows] a date, as on
 * the Upcoming page, names it in place of that. A row for a [wholeDay] comes before those at a time of
 * that day, midnight too.
 */
data class RowPlacement(
    val at: LocalDateTime,
    val upcoming: Boolean = false,
    val dated: Boolean = false,
    val shows: MailDate? = null,
    val wholeDay: Boolean = false,
)

/** Whether the row is placed by a date its mail names, on top of the Inbox. */
internal val MailMessage.isDated: Boolean
    get() = placedBy?.dated == true

/** Whether every email the list holds of this row is in a folder that stays quiet, such as Sent or Trash. */
internal val MailMessage.listedQuietly: Boolean
    get() =
        conversation?.members?.all { it.mailboxRole?.staysQuiet == true }
            ?: (location.mailboxRole?.staysQuiet == true)

/** The date and time the row shows, which also place it in a list unless a date its mail names does. */
internal val MailMessage.listedAt: ReceivedAt
    get() = placedBy?.takeUnless { it.dated }?.at?.toReceivedAt() ?: lastReceived

/**
 * A folder shown on a message's row. [color] is the saved folder color's name, null while it has
 * none or Folder colors is off. [readLater] marks the Read later folder, which the row shows as a
 * bookmark instead of a folder.
 */
data class RowFolder(
    val id: String,
    val name: String,
    val kind: FolderKind = FolderKind.Folder,
    val color: String? = null,
    val readLater: Boolean = false,
)

enum class FolderKind { Folder, Inbox }

/**
 * [brandDomain] is the From domain the message passed DMARC for, which lets its avatar show a brand logo.
 * [failedCheck] is true when it failed DMARC, which leaves the avatar as initials.
 */
@Serializable
data class MailSender(
    val name: String,
    val address: String,
    val accountKey: String = "",
    @Transient val avatar: ResolvedAvatar? = null,
    val brandDomain: String? = null,
    val failedCheck: Boolean = false,
)

/**
 * A Reply-To that gives the [sender]'s name to another address loses the name, so the reply shows
 * the address it goes to.
 */
internal fun MailSender.unlessPosingAs(sender: MailSender): MailSender {
    val borrowed =
        name.equals(sender.name, ignoreCase = true) && EmailAddressKey(address) != EmailAddressKey(sender.address)
    return if (borrowed) copy(name = "") else this
}

/** The sender's name, or the address when the name is blank. */
internal val MailSender.shownName: String
    get() = shownName(name, address)

/** ISO calendar date (YYYY-MM-DD) and 24-hour time (HH:mm), supplied by the data source. */
data class ReceivedAt(
    val date: String,
    val time: String,
) : Comparable<ReceivedAt> {
    /** This moment, which the data source gave in the device's time zone. */
    fun instant(): Instant = toLocalDateTime().toInstant(TimeZone.currentSystemDefault())

    override fun compareTo(other: ReceivedAt): Int = compareValuesBy(this, other, ReceivedAt::date, ReceivedAt::time)
}

internal fun LocalDateTime.toReceivedAt(): ReceivedAt = ReceivedAt(date.toString(), time.minuteText())

internal fun ReceivedAt.toLocalDateTime(): LocalDateTime = LocalDateTime(LocalDate.parse(date), LocalTime.parse(time))

private fun LocalTime.minuteText(): String = "${hour.toString().padStart(2, '0')}:${minute.toString().padStart(2, '0')}"

data class MailLocation(
    val mailbox: String,
    val account: String,
    /** Stable login identity; the display name is not unique. */
    val accountId: String = account,
    /** The address the account signs in with, used to show it once and look up its avatar. */
    val accountAddress: String = "",
    val accountAvatar: ResolvedAvatar? = null,
    /** The server's id for [mailbox]; empty for supplied messages. */
    val mailboxId: String = "",
    /** Every mailbox the message is in on the server, [mailboxId] among them; empty for supplied messages. */
    val mailboxIds: Set<String> = emptySet(),
    /** [mailbox]'s role, which finds the inbox whatever the server names it. */
    val mailboxRole: MailboxRole? = null,
)

data class MailAttributes(
    val unread: Boolean = false,
    /** The attachment names of the message itself. */
    val attachments: List<String> = emptyList(),
    val flagged: Boolean = false,
    /** The message carries a calendar invitation, a `text/calendar` part or an `.ics` file. */
    val invite: Boolean = false,
    /** The message has the `$answered` keyword: someone replied to it from this account. */
    val answered: Boolean = false,
    /** The message has the `$forwarded` keyword. */
    val forwarded: Boolean = false,
    /** The message has the `$draft` keyword: a saved draft, which opens in Write instead of Read. */
    val draft: Boolean = false,
    /**
     * Whether any email of the conversation has a file other than a calendar invitation, even when
     * this one has none. Invitations get their own mark from [invite] and [MailConversation.invite].
     */
    val hasAttachment: Boolean = attachments.isNotEmpty(),
)

/** A mark the user can turn on or off for one message. */
enum class MessageFlag { Read, Flagged }

/**
 * [message] with [flag] turned [on] for every email of its conversation, as the server will show it
 * once the change is saved.
 */
fun MailMessage.withFlag(
    flag: MessageFlag,
    on: Boolean,
): MailMessage =
    when (flag) {
        MessageFlag.Read -> copy(attributes = attributes.copy(unread = !on))
        MessageFlag.Flagged -> copy(attributes = attributes.copy(flagged = on))
    }.copy(
        conversation =
            conversation?.let { thread -> thread.copy(members = thread.members.map { it.withFlag(flag, on) }) },
    )

/**
 * This row narrowed to the emails of its conversation that setting [flag] to [on] changes, or null
 * when it changes none. Undo sets back only these, so a conversation with mixed marks gets each
 * email's own mark back.
 */
fun MailMessage.changedBy(
    flag: MessageFlag,
    on: Boolean,
): MailMessage? {
    val thread = conversation ?: return takeIf { hasFlag(flag) != on }
    val members = thread.members.filter { (flag in it.flags) != on }
    return if (members.isEmpty()) null else copy(conversation = thread.copy(members = members))
}

/**
 * [message] added to [folderId], or taken out of it, with every listed email of its conversation, as
 * the server will show it once the change is saved.
 */
fun MailMessage.inFolder(
    folderId: String,
    inFolder: Boolean,
): MailMessage {
    fun Set<String>.filed() = if (inFolder) this + folderId else this - folderId
    return withMailboxes(memberMailboxes.mapValues { (_, boxes) -> boxes.filed() })
        .copy(location = location.copy(mailboxIds = location.mailboxIds.filed()))
}

/**
 * Whether [flag] is on for an email that marking this row changes. A row also shows the flag of an email
 * the list does not hold, which marking the row leaves as it is.
 */
internal fun MailMessage.listedHasFlag(flag: MessageFlag): Boolean {
    val listed = conversation?.members?.takeIf { flag == MessageFlag.Flagged && it.isNotEmpty() }
    return listed?.any { flag in it.flags } ?: hasFlag(flag)
}

/** Whether [flag] is currently on for this message. */
fun MailMessage.hasFlag(flag: MessageFlag): Boolean =
    when (flag) {
        MessageFlag.Read -> !attributes.unread
        MessageFlag.Flagged -> attributes.flagged
    }
