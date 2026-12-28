package com.otusfoss.mail

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.mail.EmailAddressKey
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.BlockOutcome
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.MailingList
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.domain.MessageHtml
import com.otusfoss.mail.core.messages.domain.OwnAddresses
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.domain.RemoteImages
import com.otusfoss.mail.core.messages.domain.SenderBlocks
import com.otusfoss.mail.core.messages.domain.ThreadEmail
import com.otusfoss.mail.core.messages.domain.ThreadMember
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.presentation.FolderCleanup
import com.otusfoss.mail.core.messages.presentation.MailEdits
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.MessageMarks
import com.otusfoss.mail.core.messages.presentation.MessageMoves
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.MoveToasts
import com.otusfoss.mail.core.newsletters.domain.UnsubscribeResult
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.presentation.InboxFeedState
import com.otusfoss.mail.feature.read.domain.ConversationMessages
import com.otusfoss.mail.feature.read.domain.ConversationPages
import com.otusfoss.mail.feature.read.domain.KnownPeople
import com.otusfoss.mail.feature.read.domain.MessageHeaders
import com.otusfoss.mail.feature.read.domain.MessagePrinter
import com.otusfoss.mail.feature.read.domain.Newsletters
import com.otusfoss.mail.feature.read.presentation.CopiedCodes
import com.otusfoss.mail.feature.read.presentation.ReadDisplay
import com.otusfoss.mail.feature.read.presentation.ReadEdits
import com.otusfoss.mail.feature.read.presentation.ReadEffects
import com.otusfoss.mail.feature.read.presentation.ReadFiles
import com.otusfoss.mail.feature.read.presentation.ReadFolders
import com.otusfoss.mail.feature.read.presentation.ReadPrivacy
import com.otusfoss.mail.feature.read.presentation.ReadSender
import com.otusfoss.mail.feature.read.presentation.ReadServices
import com.otusfoss.mail.feature.read.presentation.components.NewFolderSheet
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.flow.flowOf
import kotlinx.datetime.LocalDate

/** Demo mail for the Read view: the Q4 launch thread, an invoice, and a Sentry digest. Alex reads it. */
internal object ReadViewFixtures {
    private fun person(
        name: String,
        address: String,
    ) = MailSender(name, address)

    val alex = person("Alex Doe", "alex@otus.example")
    val grace = person("Grace Hopper", "grace@navy.example")
    val radia = person("Radia Perlman", "radia@net.example")
    val katherine = person("Katherine Johnson", "katherine@nasa.example")
    val margaret = person("Margaret Knuth", "margaret@legal.example")
    val ada = person("Ada Lovelace", "ada@lovelace.example")
    private val sentry = person("Sentry", "noreply@sentry.example")
    private val team = listOf(alex, grace, radia, katherine, margaret, ada)

    val folders =
        listOf(
            MessageFolder("in", listOf("Inbox"), role = MailboxRole.Inbox),
            MessageFolder("cl", listOf("Clients"), color = "Blue"),
            MessageFolder("fn", listOf("Finance"), color = "Yellow"),
            MessageFolder("fi", listOf("Finance", "Invoices"), color = "Yellow"),
            MessageFolder("fr", listOf("Freelancing"), color = "Pink"),
            MessageFolder("ar", listOf("Archive 2025"), color = "Green"),
            MessageFolder("sp", listOf("Junk"), role = MailboxRole.Junk),
            MessageFolder("tr", listOf("Trash"), role = MailboxRole.Trash),
        )

    private fun message(
        id: String,
        from: MailSender,
        subject: String,
        body: String,
        received: ReceivedAt,
        folders: Set<String> = setOf("in"),
    ) = MailMessage(
        id,
        from,
        subject,
        body,
        received,
        MailLocation(
            "Inbox",
            "Alex",
            "acc",
            "alex@otus.example",
            mailboxId = "in",
            mailboxIds = folders,
            mailboxRole = MailboxRole.Inbox,
        ),
        emailId = id,
        to = team.filter { it != from },
        preview = body.lineSequence().firstOrNull { it.isNotBlank() && it != "Hi all," }.orEmpty(),
    )

    val thread =
        listOf(
            message("g", grace, Q4, GRACE, ReceivedAt("2026-10-12", "09:14"), setOf("in", "fi")),
            message("y", alex, Q4, "Can we meet Thursday to settle it?", ReceivedAt("2026-10-11", "18:02")),
            message("r", radia, Q4, "Infra is fine with either plan.", ReceivedAt("2026-10-11", "11:40")),
            message("k", katherine, Q4, KATHERINE, ReceivedAt("2026-10-10", "16:20")),
            message("m", margaret, Q4, MARGARET, ReceivedAt("2026-10-10", "08:55")),
            message("a", ada, Q4, "Kicking this off. Draft plan attached.", ReceivedAt("2026-10-09", "10:00")),
        )

    /** The thread's row; its newest email is in Inbox and also in Finance / Invoices. */
    val threadRow =
        thread.first().copy(
            conversation =
                MailConversation(
                    "t1",
                    thread.size,
                    ThreadEmail(grace, emptyList(), thread.first().received),
                    thread.map { it.sender },
                    answered = false,
                    members = thread.map { ThreadMember(it.emailId, it.location.mailboxIds, "in") },
                ),
        )

    val invoice =
        message("inv", ada, "Invoice October", INVOICE, ReceivedAt("2026-10-18", "09:14"), setOf("cl", "fi"))
            .copy(to = listOf(alex))

    val digest =
        message("s", sentry, "Weekly report for Otus", DIGEST, ReceivedAt("2026-10-16", "07:00"))
            .copy(to = listOf(alex))

    /** The digest from a list that takes only the one-click request. */
    val oneClickDigest = digest.copy(id = "o")

    val attachments =
        listOf(
            MailAttachment("Q4-plan-v3.pdf", "application/pdf", 245_760, "b1"),
            MailAttachment("whiteboard.jpg", "image/jpeg", 1_902_009, "b2"),
            MailAttachment("numbers.xlsx", SHEET_TYPE, 1_992_294, "b3"),
        )

    /** Each message's body: the digest is HTML with a remote image and a list to leave. */
    fun content(message: MailMessage): MessageContent =
        when (message.id) {
            "s" -> digestContent(Unsubscribe(mail = "mailto:unsubscribe@sentry.example"))
            "o" -> digestContent(Unsubscribe(web = "https://lists.example.org/u/1", oneClick = true))
            "g" -> MessageContent(message.body, truncated = false, html = null, attachments = attachments)
            else -> MessageContent(message.body, truncated = false, html = null)
        }

    private fun digestContent(unsubscribe: Unsubscribe) =
        MessageContent(
            DIGEST,
            truncated = false,
            html = MessageHtml(DIGEST_HTML, remoteContent = true),
            unsubscribe = unsubscribe,
            listName = "Sentry weekly digest",
        )

    /**
     * The Read view of [pages] for a user who owns [own], whose changes reach [writer], on behalf of
     * a list that shows none. Its toasts show in [toasts], and [launch] runs the work they wait for.
     * A mailing list has [older] mails waiting, which go to [archived]. [block] changes the rest, such as the display.
     */
    fun read(
        pages: List<MailMessage>,
        writer: RecordingWriter = RecordingWriter(),
        unsubscribed: () -> Unit = {},
        newFolder: NewFolderSheet? = null,
        own: OwnAddresses = OwnAddresses(emptyMap()),
        toasts: ToastState = ToastState(),
        launch: (suspend () -> Unit) -> Unit = {},
        older: Int = OLDER,
        archived: MutableList<String> = mutableListOf(),
        block: ReadContextBuilder.() -> Unit = {},
    ) = readContext {
        this.pages = ConversationMessages { ConversationPages(pages, complete = true) }
        folders = ReadFolders(of = { ReadViewFixtures.folders }, newFolder = newFolder)
        privacy =
            ReadPrivacy(
                { RemoteImages.Known },
                allowed = { emptyList() },
                known = KnownPeople { team.map { EmailAddressKey(it.address) }.toSet() },
                allowSender = {},
            )
        services =
            ReadServices(
                newsletters = FakeNewsletters(older, archived, unsubscribed),
                headers = MessageHeaders { emptyList() },
                edits = edits(writer, toasts),
                person = null,
                files = photoFiles(),
                categories = null,
                sender = ReadSender(SenderBlocks { BlockOutcome.Blocked }),
            )
        effects = ReadEffects(toasts, launch, CopiedCodes())
        display =
            ReadDisplay(display.showQuotes, today = { LocalDate(2026, 10, 19) })
        this.own = own
        loadContent = { flowOf(content(it)) }
        block()
    }

    /** Attachments that download as [twoTonePhoto], and a printer that prints nothing. */
    private fun photoFiles() =
        ReadFiles(downloads = PhotoAttachments(::twoTonePhoto), saved = null, printer = MessagePrinter { _, _ -> })

    /** Edits that [writer] saves, run on the main thread like the app's, with their toasts in [toasts]. */
    private fun edits(
        writer: RecordingWriter,
        toasts: ToastState,
    ): ReadEdits {
        val scope = MainScope()
        val feed = InboxFeedState(NoMail, scope)
        return ReadEdits(MailEdits(writer, scope, MoveToasts(toasts, scope)), feed)
    }

    fun actions(
        targets: List<MoveTarget> = emptyList(),
        reminders: MessageReminders? = null,
        cleanup: FolderCleanup? = null,
        saved: ActionBehavior = ActionBehavior(),
        onMove: (MailMessage, MoveTarget) -> Unit = { _, _ -> },
    ) = MessageActions(
        moves =
            MessageMoves(targets = { targets }, onMove = onMove, suggested = { null }, futureSorting = { null }),
        marks = MessageMarks(can = { _, _ -> true }, set = { _, _, _ -> }),
        ruleForSender = { null },
        readLater = { null },
        saved = { saved },
        markReadOnOpen = { true },
        cleanup = cleanup,
        reminders = reminders,
    )

    private class FakeNewsletters(
        private val older: Int,
        private val archived: MutableList<String>,
        private val unsubscribed: () -> Unit,
    ) : Newsletters {
        override suspend fun list(message: MailMessage) = MailingList("Sentry weekly digest", List(older) { "old$it" })

        override suspend fun unsubscribe(
            message: MailMessage,
            how: Unsubscribe,
        ): UnsubscribeResult {
            unsubscribed()
            return UnsubscribeResult.Done
        }

        override suspend fun archive(
            accountId: String,
            emailIds: List<String>,
        ) = archived.addAll(emailIds)
    }

    private object NoMail : MailSource {
        override suspend fun messages(scope: MailScope) = InboxSnapshot(emptyList())
    }

    private const val OLDER = 23
    private const val SHEET_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    private const val DIGEST_HTML =
        "<p>Your weekly digest is here.</p><p>12 new issues in mail, 3 regressions.</p>" +
            "<img src=\"https://sentry.example/chart.png\" width=\"320\" height=\"120\"><p>View all issues</p>"
    private const val Q4 = "Q4 launch plan"
    private const val GRACE =
        "Hi all,\n\nLet's lock it in on Thursday at 10. Two waves, EU second, never on a Friday. " +
            "I'll book the room and send an invite.\n\nGrace"
    private const val MARGARET =
        "Hi all,\n\nI went through the plan with legal this morning. Short version: two waves work, but the EU " +
            "wave needs more lead time than we assumed.\n\n1. German terms: the updated AGB need a full review.\n" +
            "2. Consent banner: the new cookie categories have to ship before the EU wave.\n\n" +
            "Proposal: US wave on 4 Nov as planned, EU wave on 18 Nov at the earliest."
    private const val KATHERINE =
        "Sounds good, Thursday 10 it is. I'll bring the updated numbers.\n\nKatherine\n\n" +
            "On 10 Oct 2026, Margaret Knuth <margaret@legal.example> wrote:\n" +
            "> I went through the plan with legal this morning. Short version: two waves work,\n" +
            "> but the EU wave needs more lead time than we assumed.\n> \n> Margaret"
    private const val INVOICE =
        "Hi Alex,\n\nattached is the invoice for October. Payment within 14 days please.\n\nThanks!\nAda"
    private const val DIGEST =
        "Your weekly digest is here.\n\n12 new issues in mail, 3 regressions. " +
            "Crash-free sessions are at 99.2%.\n\n" +
            "View all issues"
}
