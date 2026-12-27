package com.otusfoss.mail.feature.compose.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.files.PickedFile
import com.otusfoss.mail.core.files.UploadException
import com.otusfoss.mail.core.files.UploadFailure
import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.feature.compose.domain.AttachmentUploads
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Brings each of a draft's [attachments] to its account, one upload at a time, and remembers why
 * one failed. A picked file is read again from its pick. A file only the server holds, such as one
 * of a forward, downloads from the account that has it, and takes its first blob back when the
 * draft returns there. Nothing moves while [accountId] is null, as for a forward the user has not
 * touched, whose From address Write picked.
 */
internal class AttachmentTransfers(
    private val uploads: AttachmentUploads?,
    private val scope: CoroutineScope,
    private val accountId: () -> String?,
    private val attachments: () -> List<DraftAttachment>,
    private val change: ((List<DraftAttachment>) -> List<DraftAttachment>) -> Unit,
    initialSources: Map<String, PickedFile>,
) {
    /** Why each attachment's last upload failed, by its id. */
    var failures by mutableStateOf<Map<String, UploadFailure>>(emptyMap())
        private set

    /** Each picked file by its attachment's id, kept to upload it again and to draw it. */
    private val picked = initialSources.toMutableMap()

    val firstBlobs = FirstBlobs()

    private val jobs = mutableMapOf<String, Job>()

    // One file uploads at a time, so its bytes stay in memory until the server has them.
    private val uploadLock = Mutex()

    val pickedFiles: Map<String, PickedFile> get() = picked.toMap()

    /** Whether an upload still runs or waits for its turn. */
    val busy: Boolean get() = jobs.values.any { it.isActive }

    fun keep(
        id: String,
        file: PickedFile,
    ) {
        picked[id] = file
    }

    /** Ends any upload of [id] and forgets how the last one failed. */
    fun end(id: String) {
        failures -= id
        jobs.remove(id)?.cancel()
    }

    /** [end]s [id] and drops its pick. */
    fun forget(id: String) {
        end(id)
        picked -= id
    }

    fun stop() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
    }

    /** The file to read [attachment] from: its pick, or a download of what the server holds for it. */
    fun source(attachment: DraftAttachment): PickedFile? = picked[attachment.id] ?: onServer(attachment)

    /** Uploads the file of [id] to the draft's account, replacing any earlier attempt. */
    fun start(id: String) {
        val account = accountId() ?: return
        val wanted = { attachments().firstOrNull { it.id == id }?.takeIf { accountId() == account } }
        end(id)
        jobs[id] =
            scope.launch {
                val result =
                    firstBlobs.of(id, account)?.let { Result.success(it) }
                        ?: uploadLock.withLock { wanted()?.let { upload(it, account) } }
                currentCoroutineContext().ensureActive()
                // A draft moved on during the upload needs the file in its new account instead.
                val attachment = wanted()
                if (attachment == null || result == null) return@launch
                result.fold(
                    onSuccess = { store(attachment, it) },
                    onFailure = { failures += id to ((it as? UploadException)?.failure ?: UploadFailure.Failed) },
                )
            }
    }

    private suspend fun upload(
        attachment: DraftAttachment,
        account: String,
    ): Result<AttachmentBlob>? {
        val to = uploads
        val file = source(attachment)
        if (to == null || file == null) return null
        return try {
            val limit = to.maxBytes(account)
            to.upload(account, file.read(limit), file.type)
        } catch (failed: UploadException) {
            Result.failure(failed)
        }
    }

    private fun store(
        attachment: DraftAttachment,
        blob: AttachmentBlob,
    ) {
        val held = attachment.blob
        if (held != null && attachment.id !in picked) firstBlobs.keep(attachment.id, held)
        change { list -> list.map { if (it.id == attachment.id) it.copy(blob = blob) else it } }
    }

    private fun onServer(attachment: DraftAttachment): PickedFile? {
        val held = attachment.blob
        val server = uploads
        if (held == null || server == null) return null
        return PickedFile(attachment.name, attachment.type, attachment.size) { maxBytes ->
            server.download(held, attachment.type, maxBytes).getOrThrow()
        }
    }
}
