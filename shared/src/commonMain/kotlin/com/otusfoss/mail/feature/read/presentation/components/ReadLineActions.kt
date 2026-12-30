package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.State
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentActions
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.people.elements.decodeImage
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.dates.presentation.cardStored
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.presentation.drawable
import com.otusfoss.mail.core.newsletters.domain.LeftNewsletters
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.presentation.UNSUBSCRIBED
import com.otusfoss.mail.core.newsletters.presentation.UnsubscribeFlow
import com.otusfoss.mail.feature.read.domain.Newsletters
import com.otusfoss.mail.feature.read.presentation.AttachmentTransfers
import com.otusfoss.mail.feature.read.presentation.CopiedCodes
import com.otusfoss.mail.feature.read.presentation.InviteCards
import com.otusfoss.mail.feature.read.presentation.ReadContext
import com.otusfoss.mail.feature.read.presentation.ViewedFile
import kotlinx.coroutines.withContext

/**
 * What the item and the words on the card above the bar do, and how the page leaves its mailing list.
 * Downloads and requests run in the process's scope, so they finish after the page closes, and say
 * how they went in a toast.
 * A file is downloaded to the device once, for its thumbnail, Open, and Save alike; see
 * [AttachmentTransfers]. [left] holds the lists the user left. [openLink] opens a web page outside the
 * app, and [view] shows a PDF or image in the app's viewer. Show the web prompt of [leaving] once
 * beside them.
 */
internal class ReadLineActions(
    private val read: ReadContext,
    private val left: State<LeftNewsletters>,
    view: (ViewedFile) -> Unit,
    internal val openLink: (String) -> Unit,
) {
    private val toasts get() = read.effects.toasts
    internal val transfers =
        read.services.files.let { files ->
            AttachmentTransfers(
                files.downloads,
                files.saved,
                toasts,
                read.effects.launch,
                view.takeIf { files.paged != null },
            )
        }

    /** How More actions leaves a mailing list; null without newsletter services. */
    internal val leaving =
        read.services.newsletters?.let {
            val effects = read.effects
            UnsubscribeFlow(it, effects.unsubscriptions, effects.toasts, ::offerArchive, effects.launch)
        }

    /** Opening, saving, and saving every one of [files] of [message]. */
    fun files(
        message: MailMessage,
        files: List<MailAttachment>,
    ): AttachmentActions =
        AttachmentActions(
            onOpen = { index -> transfers.open(message, files[index]) },
            onSave = { index -> transfers.save(message, listOf(files[index])) },
            onSaveAll = { transfers.save(message, files) },
        )

    /** Whether [file] is kept offline, once [loadKept] has read it. */
    fun isKept(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = transfers.isKept(message, file)

    /** Reads which of [message]'s [files] are kept offline. */
    suspend fun loadKept(
        message: MailMessage,
        files: List<MailAttachment>,
    ) = transfers.loadKept(message, files)

    /**
     * A small picture of [file], when it is an image small enough to download just
     * for that: up to [THUMBNAIL_MAX_BYTES] on Wi-Fi, [METERED_THUMBNAIL_MAX_BYTES] on mobile data
     * or with Data Saver on. Null for other files or when it cannot be had. An image without a
     * size is skipped, because only a known size keeps the download within the limit.
     */
    suspend fun thumbnail(
        message: MailMessage,
        file: MailAttachment,
    ): ImageBitmap? =
        file
            .takeIf { it.drawable() && it.size in 1..thumbnailLimit }
            ?.let { transfers.bytes(message, it) }
            ?.let { withContext(CpuScheduler.shared.on(WorkPriority.High)) { decodeImage(it, THUMBNAIL_PIXELS) } }

    private val thumbnailLimit: Long
        get() =
            read.services.files.network
                .let { if (it.metered || it.dataSaver) METERED_THUMBNAIL_MAX_BYTES else THUMBNAIL_MAX_BYTES }

    /** The pages' calendar invitations, once found. */
    internal val invites =
        InviteCards(read.services.invites, read.effects) { message, invite ->
            read.services.dates.cardStored(message.key, invite.stored, invite.zone)
        }

    /** What the pages looked up beside their bodies. */
    val found = PageLookups()

    /** The dates in mail. */
    val dates get() = read.services.dates

    /** When one-time codes end. */
    val codeEnds get() = read.display.codeEnds

    /** What the date's line asks: the calendar, and whether files can be opened. */
    val services get() = read.services

    /** How the date's line loads the mail that holds its date, for that mail's files. */
    val loadContent get() = read.loads.content

    /** Which recipients a sent mail did not reach; null when the server cannot say. */
    val deliveries get() = read.services.deliveries

    /** Why a mail came back; null where nothing keeps reminders. */
    val reminders get() = read.services.reminders

    /** The mails whose code the user copied. */
    val copiedCodes: CopiedCodes get() = read.effects.copiedCodes

    /** Confirms a copy that leaves no other mark. */
    fun sayCopied() = toasts.show(ToastMessage("Copied", group = CopiedToast))

    /** Whether the user still gets the list of [message], which takes [how]. */
    fun subscribed(
        message: MailMessage,
        how: Unsubscribe,
    ): Boolean = !left.value.covers(SubscriptionKey.of(message, how), message.received.instant())

    /** Unsubscribes from [message]'s list, then offers to archive its older mail. */
    fun unsubscribe(
        message: MailMessage,
        how: Unsubscribe,
    ) {
        leaving?.unsubscribe(message, how, openLink)
    }

    private suspend fun offerArchive(message: MailMessage) {
        val lists = read.services.newsletters ?: return
        val older = lists.list(message)?.olderIds.orEmpty()
        if (older.isEmpty()) return
        val archive = UiAction("Archive ${older.size}") { archive(lists, message.location.accountId, older) }
        toasts.show(ToastMessage(UNSUBSCRIBED, archive))
    }

    /** Archives [emailIds] of a list the user left, once the Undo toast closes, as with [unsubscribe]. */
    private fun archive(
        lists: Newsletters,
        accountId: String,
        emailIds: List<String>,
    ) {
        val archive = {
            read.effects.launch {
                if (!lists.archive(accountId, emailIds)) toasts.show(ToastMessage("Couldn't archive them. Try again."))
            }
        }
        toasts.show(ToastMessage("Archived", UiAction("Undo") {}, onClose = archive))
    }
}

private data object CopiedToast

/** The largest image the app downloads only to show its picture, on Wi-Fi, which fits most phone photos. */
private const val THUMBNAIL_MAX_BYTES = 20L * 1024 * 1024

/** The same on mobile data or with Data Saver on, which mostly fits screenshots. */
private const val METERED_THUMBNAIL_MAX_BYTES = 2L * 1024 * 1024

/** Enough pixels for a 40 dp tile on a dense screen. */
private const val THUMBNAIL_PIXELS = 160
