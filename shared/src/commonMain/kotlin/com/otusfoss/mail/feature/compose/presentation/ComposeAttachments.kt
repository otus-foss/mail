package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.designsystem.mail.compose.elements.RichText
import com.otusfoss.mail.core.files.AttachmentFiles
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.settings.domain.PhotoCleaning
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/**
 * The files attached to a draft of [accountId]. Each picked file uploads at once, and again when
 * the draft moves to another account; [attachments] and [change] read and edit the draft's list.
 * A file only the server holds, as one a forward carries, downloads from there first. A picked
 * image goes into [body] at the cursor; it can switch to a file and back, and deleting it from the
 * text removes it. Without [files] and [uploads], nothing can be attached. Photos lose their
 * metadata and names as the services' cleaning choice says, which [cleaning] may ask about first.
 */
class ComposeAttachments(
    services: ComposeAttachmentServices,
    private val scope: CoroutineScope,
    private val body: RichText,
    private val accountId: () -> String?,
    private val attachments: () -> List<DraftAttachment>,
    private val change: ((List<DraftAttachment>) -> List<DraftAttachment>) -> Unit,
    initialSources: Map<String, PickedFile> = emptyMap(),
) {
    private val files = services.files
    private val uploads = services.uploads
    val canAttach: Boolean get() = files != null && uploads != null

    /** Whether picked photos lose their metadata and names, which may ask the user first. */
    val cleaning = PhotoCleaningQuestion(services.cleaning)

    private val transfers =
        AttachmentTransfers(uploads, scope, accountId, attachments, change, initialSources)

    /** Why each attachment's last upload failed, by its id; its chip offers Retry. */
    val failures: Map<String, UploadFailure> get() = transfers.failures

    /** Sources stay available to Undo, without copying their file bytes into the draft. */
    val sourceFiles: Map<String, PickedFile> get() = transfers.pickedFiles

    internal val firstBlobs: FirstBlobs get() = transfers.firstBlobs

    /** Whether a file is still on its way to the server. */
    internal val busy: Boolean get() = transfers.busy

    /** A closed composer must not publish upload results into a later editing session. */
    fun stop() = transfers.stop()

    // Drawing reads apart from the upload queue, so an inline image shows while uploads wait.
    private val drawLock = Mutex()

    /** Whether [attachment] is still on its way to the draft's account. */
    fun uploading(attachment: DraftAttachment): Boolean =
        accountId()?.let { !attachment.uploadedTo(it) && attachment.id !in failures } ?: false

    /** Lets the user pick files and attaches each of them. */
    fun attach() {
        val from = files ?: return
        scope.launch { cleaning.cleanedAsChosen(from.pick()).forEach(::add) }
    }

    fun remove(id: String) {
        val attachment = attachments().firstOrNull { it.id == id }
        if (attachment?.inline == true) body.images.remove(attachment.source)
        transfers.forget(id)
        change { list -> list.filterNot { it.id == id } }
    }

    /** Shows an image in the body at the cursor, or takes it out and attaches it as a file. */
    fun showInline(
        id: String,
        inline: Boolean,
    ) {
        val attachment = attachments().firstOrNull { it.id == id } ?: return
        change { list -> list.map { if (it.id == id) it.copy(inline = inline) else it } }
        if (inline) body.images.insert(attachment.source) else body.images.remove(attachment.source)
    }

    /** Lets the user pick another image to show where the image of [id] is, at its size. */
    fun replace(id: String) {
        val from = files ?: return
        scope.launch {
            val chosen = from.pick().firstOrNull { it.type.startsWith("image/") } ?: return@launch
            val file = cleaning.cleanedAsChosen(listOf(chosen)).single()
            val old = attachments().firstOrNull { it.id == id } ?: return@launch
            val new = newAttachment(file).copy(inline = true)
            transfers.forget(id)
            transfers.keep(new.id, file)
            change { list -> list.map { if (it.id == id) new else it } }
            body.images.replace(old.source, new.source)
            retry(new.id)
        }
    }

    /** The bytes of the file whose image the body shows at [source], while they can be read. */
    suspend fun bytes(source: String): ByteArray? =
        attachments()
            .firstOrNull { it.source == source }
            ?.let(transfers::source)
            ?.let { file ->
                drawLock.withLock {
                    try {
                        file.read()
                    } catch (expected: UploadException) {
                        null
                    }
                }
            }

    /**
     * Uploads every file again whenever the draft moves to another account, and removes an inline
     * image the user deleted from the text. Runs until cancelled.
     */
    suspend fun follow() =
        coroutineScope {
            launch {
                snapshotFlow(accountId).filterNotNull().collect { account ->
                    val (there, missing) = attachments().partition { it.uploadedTo(account) }
                    there.forEach { transfers.end(it.id) }
                    missing.forEach { retry(it.id) }
                }
            }
            snapshotFlow { body.images.sources }.drop(1).collect { sources ->
                attachments().filter { it.inline && it.source !in sources }.forEach { remove(it.id) }
            }
        }

    private fun add(file: PickedFile) {
        val attachment = newAttachment(file)
        val shown = attachment.copy(inline = attachment.image)
        transfers.keep(shown.id, file)
        change { it + shown }
        if (shown.inline) body.images.insert(shown.source)
        retry(shown.id)
    }

    /** Uploads the file again, replacing any earlier attempt. */
    fun retry(id: String) = transfers.start(id)
}

@OptIn(ExperimentalUuidApi::class)
private fun newAttachment(file: PickedFile) = DraftAttachment(Uuid.random().toString(), file.name, file.type, file.size)

/** Where the body's HTML points at an inline image (RFC 2392). */
internal val DraftAttachment.source: String get() = "cid:$cid"

/**
 * The platform picker and account uploader used by the attachment editor, and whether attached
 * photos lose their metadata and names; without a [cleaning] choice, files attach as picked.
 */
class ComposeAttachmentServices(
    val files: AttachmentFiles?,
    val uploads: AttachmentUploads?,
    val cleaning: () -> PhotoCleaning = { PhotoCleaning.Never },
)
