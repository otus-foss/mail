package com.otusfoss.mail.feature.read.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.categories.domain.CategoryPlacement
import com.otusfoss.mail.core.categories.domain.InboxCategories
import com.otusfoss.mail.core.categories.domain.MailCategory
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.files.SavedFiles
import com.otusfoss.mail.core.messages.domain.ComposeRequest
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.NetworkCost
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.messages.domain.SenderBlocks
import com.otusfoss.mail.core.messages.presentation.actions.ScheduledActions
import com.otusfoss.mail.core.messages.presentation.empty
import com.otusfoss.mail.core.newsletters.domain.Unsubscriptions
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.core.settings.domain.ImageRoute
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.Deliveries
import com.otusfoss.mail.feature.read.domain.Invites
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.domain.LinkCheck
import com.otusfoss.mail.feature.read.domain.MessageHeaders
import com.otusfoss.mail.feature.read.domain.MessagePrinter
import com.otusfoss.mail.feature.read.domain.Newsletters
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import com.otusfoss.mail.feature.read.domain.SenderMails
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet
import com.otusfoss.mail.feature.read.presentation.components.PersonSheet
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock

/**
 * What the Read view needs beyond the list's actions: how it [loads] the conversation, the folders
 * of a message, the privacy setting for remote images, the services behind its strips and menu,
 * [effects] for toasts and work that outlives the page, how its pages [display], and who [replies]
 * come from and how they start.
 */
class ReadContext(
    val loads: ReadLoads,
    val folders: ReadFolders,
    val privacy: ReadPrivacy,
    val services: ReadServices,
    val effects: ReadEffects,
    val display: ReadDisplay,
    val replies: ReadReplies,
)

/**
 * The conversation's [pages], [content], which loads a page's full body, then with its inline
 * images, and [links], which checks where the links in it go.
 */
class ReadLoads(
    val pages: ConversationMessages,
    val content: (MailMessage) -> Flow<MessageContent?>,
    val links: LinkCheck,
)

/**
 * The user's [own] addresses, which replies leave out, [onCompose], which opens a draft for a reply
 * or forward, and what a message waiting in Scheduled can do instead, [scheduled].
 */
class ReadReplies(
    val own: OwnAddresses,
    val onCompose: (ComposeRequest) -> Unit,
    val scheduled: ScheduledActions? = null,
)

/**
 * How the Read view shows its pages: [showQuotes] tells whether replies show text quoted from
 * earlier messages of the conversation, [zen] whether the view keeps to the message, its control
 * panel, and its bar, which [setZen] saves, [today] is the day dates are shown against, and
 * [codeEnds] says when the one-time codes on its pages end.
 */
class ReadDisplay(
    val showQuotes: () -> Boolean,
    val zen: () -> Boolean,
    val setZen: (Boolean) -> Unit,
    val today: () -> LocalDate = {
        Clock.System
            .now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
    },
    val codeEnds: CodeEnds = CodeEnds(),
)

/**
 * The folders of a message's account as the Read view names them. [cameFrom] is the folders the
 * list shows the message from, which the strips leave out; empty without a folder context.
 * [newFolder] shows the New folder sheet for an account until it runs its `onDismiss`; null where
 * folders cannot be made.
 */
class ReadFolders(
    val of: (MailMessage) -> List<MessageFolder>,
    val cameFrom: (MailMessage) -> Set<String>,
    val newFolder: NewFolderSheet?,
)

/**
 * When remote images load: the saved [setting], the [allowed] senders, and the [known] people of
 * an account. [allowSender] adds an address to the allowed senders. The saved [route] says how
 * they travel; on a relay route the page shows them from the device, through [relay].
 */
class ReadPrivacy(
    val setting: () -> RemoteImages,
    val allowed: () -> List<String>,
    val known: KnownPeople,
    val allowSender: (String) -> Unit,
    val route: () -> ImageRoute = { ImageRoute.Direct },
    val relay: ReadRelay = ReadRelay(),
)

/**
 * Attachments and printing: [downloads] brings files to the device and keeps them offline, [saved]
 * opens and saves them. Each is null where the platform or account has none.
 */
class ReadFiles(
    val downloads: OfflineAttachments?,
    val saved: SavedFiles?,
    val printer: MessagePrinter?,
    val network: NetworkCost = NetworkCost.Free,
)

/**
 * The services behind the newsletter strip and the ⋯ menu, including the [edits] the view makes,
 * [person], what tapping a person or the menu's contact entries open, and the Inbox's
 * [categories]; each is null where none is wired, and without [person] the pills stay plain.
 * [files] handles attachments and printing, [sender] acts on the message's sender, and
 * [deliveries] says which recipients a sent mail did not reach, [invites] reads and answers the
 * calendar invitations that mail brings, [events] holds the dates the mail names and which of them
 * are in the calendar, and [reminders] tell why a mail came back.
 */
class ReadServices(
    val newsletters: Newsletters?,
    val headers: MessageHeaders?,
    val edits: ReadEdits?,
    val person: PersonSheet?,
    val files: ReadFiles,
    val categories: ReadCategories?,
    val sender: ReadSender,
    val deliveries: Deliveries? = null,
    val invites: Invites? = null,
    val events: DateEvents = DateEvents(MailDates()),
    val reminders: Reminders? = null,
) {
    /** The dates in mail. */
    val dates: MailDates get() = events.dates
}

/**
 * What the Read view does with a message's sender: [blocks] sends their mail to Spam, and [mail]
 * lists their other mail. Each is null where none is wired.
 */
class ReadSender(
    val blocks: SenderBlocks?,
    val mail: ReadSenderMail? = null,
)

/** A sender's other mail: [find] looks it up, and [open] opens one of them by its login and email id. */
class ReadSenderMail(
    val find: SenderMails,
    val open: (loginId: String, emailId: String) -> Unit,
)

/**
 * The Inbox's categories as the Read view offers them: the saved [settings], and [choose], which
 * puts a sender's mail in a category from now on, or hands it back to the classifier with null.
 */
class ReadCategories(
    val settings: () -> InboxCategories,
    val choose: (sender: String, category: MailCategory?) -> Unit,
) {
    /** Where the Inbox shows [row] and why; null while categories are off. */
    fun placement(row: MailMessage): CategoryPlacement? =
        settings().takeIf { it.enabled }?.placement(row.sender.address, row.category)
}

/**
 * The Read view's [toasts], and [launch], which runs work in the process's scope, so an
 * unsubscribe sent once its Undo toast closes still runs after the page, or the activity, has
 * closed. [unsubscriptions] knows which lists the user left, here or on the Subscriptions page, and
 * [archived] whose older mail went too, so a reopened message's strip stands where it did.
 */
class ReadEffects(
    val toasts: ToastState,
    val launch: (suspend () -> Unit) -> Unit,
    val archived: ArchivedNewsletters,
    val unsubscriptions: Unsubscriptions = Unsubscriptions(),
)
