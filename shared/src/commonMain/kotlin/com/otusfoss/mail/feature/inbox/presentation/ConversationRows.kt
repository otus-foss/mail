package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.ResolvedAvatar
import com.otusfoss.core.avatar.generatedAvatar
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.inbox.components.CompactRowText
import com.otusfoss.core.designsystem.mail.inbox.components.CountPlacement
import com.otusfoss.core.designsystem.mail.inbox.components.RowFolderIcon
import com.otusfoss.core.designsystem.mail.inbox.components.RowLine
import com.otusfoss.core.designsystem.mail.inbox.components.RowMark
import com.otusfoss.core.designsystem.mail.inbox.components.RowTextPart
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_inbox
import com.otusfoss.core.designsystem.resources.symbol_notifications
import com.otusfoss.core.designsystem.resources.symbol_reply
import com.otusfoss.core.designsystem.shared.rows.components.EntrySize
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.codes.domain.CodeMail
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.domain.findSignInCode
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.messages.domain.FolderKind
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.RowFolder
import com.otusfoss.mail.core.messages.domain.SenderLine
import com.otusfoss.mail.core.messages.domain.listedAt
import com.otusfoss.mail.core.messages.domain.receivedOn
import com.otusfoss.mail.core.messages.domain.senderLine
import com.otusfoss.mail.core.messages.domain.threadSubject
import com.otusfoss.mail.core.messages.presentation.avatar
import com.otusfoss.mail.core.messages.presentation.components.presetTimeLabel
import com.otusfoss.mail.core.messages.presentation.listDateLabel
import com.otusfoss.mail.core.settings.domain.ListOrder
import com.otusfoss.mail.core.settings.domain.MailListLayout
import com.otusfoss.mail.core.settings.domain.PreviewLines
import com.otusfoss.mail.core.settings.domain.RowSize
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.mayHaveShipment
import com.otusfoss.mail.core.tracking.domain.previewShipment
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime

typealias ShipmentLookup = (MailMessage) -> Flow<Shipment?>

/** How a list draws its rows: the user's Mail list settings and the user's own addresses. */
data class RowLook(
    val layout: MailListLayout = MailListLayout(),
    val own: OwnAddresses = OwnAddresses(emptyMap()),
    /** The avatar of each own address, by login id and address. */
    val ownAvatars: Map<Pair<String, EmailAddressKey>, ResolvedAvatar> = emptyMap(),
    val junk: Map<String, Set<String>> = emptyMap(),
    val trackForwards: Boolean = false,
    val cachedShipment: ShipmentLookup? = null,
    val inboxShipments: Map<String, Shipment?> = emptyMap(),
) {
    internal fun previewCode(message: MailMessage) =
        findSignInCode(CodeMail(message.subject, listOf(message.preview.ifBlank { message.body })))

    internal fun previewShipment(
        message: MailMessage,
        code: SignInCode?,
    ): Shipment? =
        when {
            code != null -> null
            message.id in inboxShipments -> inboxShipments[message.id]
            else -> message.previewShipment(junk[message.location.accountId].orEmpty(), trackForwards)
        }

    internal fun bodyLookup(
        message: MailMessage,
        code: SignInCode?,
    ): ShipmentLookup? =
        cachedShipment?.takeIf {
            code == null && message.id !in inboxShipments &&
                message.mayHaveShipment(junk[message.location.accountId].orEmpty())
        }
}

/**
 * One conversation row, worked out before composition so scrolling only draws. [read] rows step
 * back unless they are selected. [size] is how tall the row is. [badge] is the address the
 * conversation came to, shown only when the list mixes addresses. [code] is the one-time code its
 * subject and preview give.
 */
data class ConversationRowModel(
    val text: CompactRowText,
    val read: Boolean,
    val badge: ResolvedAvatar?,
    val size: EntrySize,
    val code: SignInCode? = null,
    val shipment: Shipment? = null,
    val cachedShipment: ShipmentLookup? = null,
)

/**
 * Each of [messages]' rows by message id, with the badge of the address each came to when
 * [mixed], by default when they came to several of the user's addresses.
 */
fun conversationRows(
    messages: List<MailMessage>,
    look: RowLook,
    dateFormatter: DateFormatter,
    today: LocalDate,
    mixed: Boolean = mixesAddresses(messages, look.own),
): Map<String, ConversationRowModel> {
    val receivedOn = messages.associate { it.id to it.receivedOn(look.own) }
    return messages.associate { message ->
        message.id to
            message.rowModel(
                look,
                receivedOn[message.id]?.takeIf { mixed },
                message.dateLabel(look.layout, dateFormatter, today),
            )
    }
}

/** When the mail came, or when a row that waits comes back, such as "Mon Oct 19, 8:00". */
private fun MailMessage.dateLabel(
    layout: MailListLayout,
    dates: DateFormatter,
    today: LocalDate,
): String =
    placedBy
        ?.takeIf { it.upcoming }
        ?.let { dates.presetTimeLabel(it.at, today.atTime(0, 0)) }
        ?: dates.listDateLabel(listedAt, today, layout)

/** Whether [messages] came to more than one of the user's addresses, so their rows say which. */
fun mixesAddresses(
    messages: List<MailMessage>,
    own: OwnAddresses,
): Boolean =
    messages
        .mapNotNull { it.receivedOn(own)?.lowercase() }
        .distinct()
        .size > 1

private fun MailMessage.rowModel(
    look: RowLook,
    receivedOn: String?,
    date: String,
): ConversationRowModel {
    val layout = look.layout
    val people = senderLine(look.own)
    val shownSubject = threadSubject(subject).ifBlank { NO_SUBJECT }
    val count = conversation?.messageCount?.takeIf { it >= 2 }
    val shownFolders = if (layout.folderIcons) labels.filterNot { it.readLater } else emptyList()
    val subjectLine = RowLine(listOf(RowTextPart(shownSubject)))
    val peopleLine = people.toLine()
    val previewText = preview.ifBlank { body }
    val rowMarks = marks(people)
    val text =
        CompactRowText(
            first = if (layout.order == ListOrder.SenderFirst && layout.showSender) peopleLine else subjectLine,
            second =
                when {
                    !layout.showSender -> RowLine(listOf(RowTextPart(previewText)))
                    layout.order == ListOrder.SenderFirst -> subjectLine
                    else -> peopleLine
                }.after(returnedLine),
            trailing = date,
            count = count?.toString(),
            countPlacement =
                when {
                    !layout.showSender -> CountPlacement.BeforeTrailing
                    layout.order == ListOrder.SenderFirst -> CountPlacement.AfterSecond
                    else -> CountPlacement.AfterFirst
                },
            marks = rowMarks,
            folders = shownFolders.take(MAX_FOLDERS).map { it.icon() },
            moreFolders = (shownFolders.size - MAX_FOLDERS).coerceAtLeast(0),
            preview = previewText,
            previewLines = if (layout.showSender) layout.preview.lines else 0,
            description = description(shownSubject, count, people, date, rowMarks, shownFolders, receivedOn),
            stateLabel = if (attributes.unread) "Unread" else "Read",
        )
    val code = look.previewCode(this)
    val shipment = look.previewShipment(this, code)
    return ConversationRowModel(
        text,
        read = looksRead,
        size = layout.size.entrySize,
        badge =
            receivedOn?.let {
                look.ownAvatars[location.accountId to EmailAddressKey(it)]
                    ?: ResolvedAvatar(generatedAvatar(location.account, it))
            },
        code = code,
        shipment = shipment,
        cachedShipment = look.bodyLookup(this, code),
    )
}

private fun MailMessage.marks(people: SenderLine): List<RowMark> =
    listOfNotNull(
        RowMark.Answered.takeIf { (conversation?.answered ?: attributes.answered) && people !is SenderLine.YouTo },
        RowMark.Attachment.takeIf { attributes.hasAttachment },
        RowMark.Invite.takeIf { conversation?.invite ?: attributes.invite },
        RowMark.Flagged.takeIf { attributes.flagged },
        RowMark.ReadLater.takeIf { labels.any { it.readLater } },
    )

/** This line behind [reason], why the mail came back, when there is one. */
private fun RowLine.after(reason: String?): RowLine =
    if (reason == null) {
        this
    } else {
        RowLine(
            listOf(RowTextPart(reason), RowTextPart(" · ", quiet = true)) + parts,
            icon = Res.drawable.symbol_notifications,
        )
    }

private fun SenderLine.toLine(): RowLine =
    when (this) {
        is SenderLine.From -> RowLine(listOf(RowTextPart(name)) + others.morePart())
        is SenderLine.YouTo -> repliedLine
    }

private val SenderLine.YouTo.repliedLine: RowLine
    get() =
        RowLine(
            listOf(RowTextPart("You"), RowTextPart(" to", quiet = true), RowTextPart(" $name")) + others.morePart(),
            icon = Res.drawable.symbol_reply,
        )

private fun Int.morePart(): List<RowTextPart> =
    if (this > 0) listOf(RowTextPart(" +$this", quiet = true)) else emptyList()

private fun RowFolder.icon(): RowFolderIcon =
    when (kind) {
        FolderKind.Inbox -> RowFolderIcon(color = null, icon = Res.drawable.symbol_inbox)
        FolderKind.Folder -> RowFolderIcon(FolderColor.named(color).takeIf { it != FolderColor.Default })
    }

/** What TalkBack reads for the row, built from what it shows. */
private fun MailMessage.description(
    subject: String,
    count: Int?,
    people: SenderLine,
    date: String,
    marks: List<RowMark>,
    folders: List<RowFolder>,
    receivedOn: String?,
): String =
    buildList {
        add(if (attributes.unread) "Unread" else "Read")
        add(subject + (count?.let { ", $it messages" } ?: ""))
        add(people.spoken())
        add(date)
        returnedLine?.let(::add)
        addAll(marks.map { it.spoken })
        if (folders.isNotEmpty()) add(folders.joinToString(prefix = "Folders: ") { it.name })
        if (receivedOn != null) add("Received on $receivedOn")
    }.joinToString(". ", postfix = ".")

private val RowMark.spoken: String
    get() =
        when (this) {
            RowMark.Answered -> "Answered"
            RowMark.Attachment -> "Attachment"
            RowMark.Invite -> "Invitation"
            RowMark.Flagged -> "Flagged"
            RowMark.ReadLater -> "Read later"
        }

private fun SenderLine.spoken(): String =
    when (this) {
        is SenderLine.From -> "From $name${others.spokenOthers()}"
        is SenderLine.YouTo -> "You replied last to $name${others.spokenOthers()}"
    }

private fun Int.spokenOthers(): String =
    when {
        this <= 0 -> ""
        this == 1 -> " and 1 other"
        else -> " and $this others"
    }

private val PreviewLines.lines: Int
    get() =
        when (this) {
            PreviewLines.Off -> 0
            PreviewLines.One -> 1
            PreviewLines.Two -> 2
        }

private val RowSize.entrySize: EntrySize
    get() =
        when (this) {
            RowSize.Compact -> EntrySize.Compact
            RowSize.Comfortable -> EntrySize.Comfortable
        }

private const val MAX_FOLDERS = 2
private const val NO_SUBJECT = "(No subject)"

/** Whether the row steps back as read mail does; drafts and mail in Drafts, Scheduled, and Sent never do. */
private val MailMessage.looksRead: Boolean
    get() = !attributes.unread && !attributes.draft && location.mailboxRole?.holdsOwnMail != true
