package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.State
import androidx.compose.ui.graphics.ImageBitmap
import com.otusfoss.core.designsystem.mail.attachments.components.AttachmentActions
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.people.elements.decodeImage
import com.otusfoss.mail.core.dates.presentation.cardStored
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailingList
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import com.otusfoss.mail.core.messages.presentation.drawable
import com.otusfoss.mail.core.newsletters.domain.LeftNewsletters
import com.otusfoss.mail.core.newsletters.domain.SubscriptionKey
import com.otusfoss.mail.core.newsletters.presentation.UnsubscribeFlow
import com.otusfoss.mail.feature.read.presentation.AttachmentTransfers
import com.otusfoss.mail.feature.read.presentation.InviteCards
import com.otusfoss.mail.feature.read.presentation.NewsletterStep
import com.otusfoss.mail.feature.read.presentation.ReadContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What the lines above a page's text do with its files and its mailing list. Downloads and requests run
 * in the process's scope, so they finish after the page closes, and say how they went in a toast.
 * A file is downloaded to the device once, for its thumbnail, Open, and Save alike; see
 * [AttachmentTransfers]. [left] holds the lists the user left. [openLink] opens a web page outside the
 * app. Show the web prompt of [leaving] once beside them.
 */
internal class ReadLineActions(
    private val read: ReadContext,
    private val left: State<LeftNewsletters>,
    internal val openLink: (String) -> Unit,
) {
    private val toasts get() = read.effects.toasts
    private val archived get() = read.effects.archived
    internal val transfers =
        AttachmentTransfers(read.services.files.downloads, read.services.files.saved, toasts, read.effects.launch)

    /** How the newsletter line leaves a list; null without newsletter services. */
    internal val leaving =
        read.services.newsletters?.let {
            UnsubscribeFlow(it, read.effects.unsubscriptions, read.effects.toasts, read.effects.launch)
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
            ?.let { withContext(Dispatchers.Default) { decodeImage(it, THUMBNAIL_PIXELS) } }

    private val thumbnailLimit: Long
        get() =
            read.services.files.network
                .let { if (it.metered || it.dataSaver) METERED_THUMBNAIL_MAX_BYTES else THUMBNAIL_MAX_BYTES }

    /** The pages' calendar invitations, once found. */
    internal val invites =
        InviteCards(read.services.invites, read.effects) { message, invite ->
            read.services.dates.cardStored(message.key, invite.stored, invite.zone)
        }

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

    /** Where the newsletter line of [message], whose list takes [how], stands. */
    fun step(
        message: MailMessage,
        how: Unsubscribe,
    ): NewsletterStep =
        when {
            !left.value.covers(
                SubscriptionKey.of(message, how),
                message.received.instant(),
            ) -> NewsletterStep.Subscribed

            message in archived -> NewsletterStep.Archived

            else -> NewsletterStep.Unsubscribed
        }

    /** The mailing list [message] came from; null when it is from none or the server failed. */
    suspend fun list(message: MailMessage): MailingList? = read.services.newsletters?.list(message)

    /** Unsubscribes from [message]'s list; its [step] shows that at once. */
    fun unsubscribe(
        message: MailMessage,
        how: Unsubscribe,
    ) {
        leaving?.unsubscribe(message, how, openLink)
    }

    /**
     * Archives the [list]'s older mail, after unsubscribing. The line goes at once and the mail
     * moves only when the Undo toast closes, as with [unsubscribe].
     */
    fun archiveOlder(
        message: MailMessage,
        list: MailingList,
    ) {
        val lists = read.services.newsletters ?: return
        archived.add(message)
        val undo = UiAction("Undo") { archived.remove(message) }
        val archive = {
            read.effects.launch {
                if (!lists.archive(message.location.accountId, list.olderIds)) {
                    archived.remove(message)
                    toasts.show(ToastMessage("Couldn't archive them. Try again."))
                }
            }
        }
        toasts.show(ToastMessage("Archived", undo, onClose = archive))
    }
}

/** The largest image the app downloads only to show its picture, on Wi-Fi, which fits most phone photos. */
private const val THUMBNAIL_MAX_BYTES = 20L * 1024 * 1024

/** The same on mobile data or with Data Saver on, which mostly fits screenshots. */
private const val METERED_THUMBNAIL_MAX_BYTES = 2L * 1024 * 1024

/** Enough pixels for a 40 dp tile on a dense screen. */
private const val THUMBNAIL_PIXELS = 160
