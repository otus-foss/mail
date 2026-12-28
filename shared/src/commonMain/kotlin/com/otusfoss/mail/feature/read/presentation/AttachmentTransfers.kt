package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.core.files.SavedFiles
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * Opens, saves, and keeps a page's files. Each goes to the device first; while one downloads, a
 * toast shows how far it is, and its Cancel stops the download. After a file opens, its toast
 * offers to keep it offline, or to remove a kept copy. Work runs through [work], in the
 * process's scope, so it finishes after the page closes; a file whose page has [left] by then does
 * not open over whatever the user does next, and its toast offers to open it instead.
 */
internal class AttachmentTransfers(
    private val offline: OfflineAttachments?,
    private val saved: SavedFiles?,
    private val toasts: ToastState,
    private val work: (suspend () -> Unit) -> Unit,
) {
    private val kept = mutableStateMapOf<String, Boolean>()

    /** Whether the page whose files these are has closed. */
    var left: Boolean = false

    /** Whether [file] is kept offline, once [loadKept] or a keep has said. */
    fun isKept(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = kept[key(message, file)] == true

    /** Reads which of [message]'s [files] are kept offline. */
    suspend fun loadKept(
        message: MailMessage,
        files: List<MailAttachment>,
    ) {
        val offline = offline ?: return
        files.forEach { kept[key(message, it)] = offline.isKept(message, it) }
    }

    /** [file] on the device for a thumbnail; null when it cannot be had. */
    suspend fun fetchForThumbnail(
        message: MailMessage,
        file: MailAttachment,
    ): StoredFile? = offline?.fetchForThumbnail(message, file)

    fun open(
        message: MailMessage,
        file: MailAttachment,
    ) {
        // Some platforms have nowhere to put a file yet, so the tap says that it did nothing.
        val saved = saved ?: return toasts.show(notOpened(file, Any()))
        work {
            val group = Any()
            val stored = download(message, listOf(file), "Downloading ${file.name}", group) { it }.single()
            if (stored == null) return@work toasts.show(ToastMessage("Couldn't download ${file.name}", group = group))
            val open =
                suspend {
                    val opened = saved.open(stored)
                    toasts.show(if (opened) opened(message, file, stored, group) else notOpened(file, group))
                }
            if (left) {
                toasts.show(ToastMessage("Downloaded ${file.name}", UiAction("Open") { work(open) }, group))
            } else {
                open()
            }
        }
    }

    fun save(
        message: MailMessage,
        files: List<MailAttachment>,
    ) {
        val saved = saved ?: return toasts.show(ToastMessage(notSaved(files)))
        // A download can take a while, so the tap answers at once and the outcome replaces it.
        val group = Any()
        val saving = if (files.size == 1) "Saving ${files.single().name}" else "Saving ${files.size} files"
        toasts.show(ToastMessage("$saving…", group = group, sticky = true))
        work {
            // Each file is copied out before the next comes, which may push it out of the cache.
            val copied = download(message, files, saving, group) { it != null && saved.save(it) }
            val failed = files.zip(copied).filterNot { it.second }.map { it.first }
            val text = if (failed.isEmpty()) "Saved to Downloads" else notSaved(failed)
            toasts.show(ToastMessage(text, group = group))
        }
    }

    /**
     * Downloads [files] in order and gives each to [then], null for one that failed, before the
     * next starts; returns what [then] made of them. Once bytes arrive, a
     * sticky toast in [group] shows [label] with the share received of all of them; its Cancel
     * stops the downloads, and this throws the cancellation to the caller.
     */
    private suspend fun <T> download(
        message: MailMessage,
        files: List<MailAttachment>,
        label: String,
        group: Any,
        then: suspend (StoredFile?) -> T,
    ): List<T> {
        val offline = offline ?: return files.map { then(null) }
        val total = files.sumOf { it.size }.coerceAtLeast(1)
        val received = MutableStateFlow(-1L)
        return coroutineScope {
            val transfer = coroutineContext.job
            val cancel =
                UiAction("Cancel") {
                    transfer.cancel()
                    toasts.show(ToastMessage("Download canceled", group = group))
                }
            val shown =
                launch {
                    received
                        .filter { it >= 0 }
                        .map { percent(it, total) }
                        .distinctUntilChanged()
                        .collect { toasts.show(ToastMessage("$label · $it%", cancel, group, sticky = true)) }
                }
            var done = 0L
            val results =
                buildList {
                    for (file in files) {
                        add(then(offline.fetch(message, file) { received.value = done + it }))
                        done += file.size
                    }
                }
            shown.cancel()
            results
        }
    }

    /** The toast after [file] opened: keep it offline, or remove the kept copy. */
    private fun opened(
        message: MailMessage,
        file: MailAttachment,
        stored: StoredFile,
        group: Any,
    ): ToastMessage =
        if (stored.kept) {
            ToastMessage("${file.name} is kept offline", UiAction("Remove") { remove(message, file) }, group)
        } else {
            ToastMessage("Opened ${file.name}", UiAction("Keep offline") { keep(message, file) }, group)
        }

    fun keep(
        message: MailMessage,
        file: MailAttachment,
    ) {
        val offline = offline ?: return
        work {
            val stored = offline.keep(message, file)
            kept[key(message, file)] = stored != null
            val text = if (stored != null) "Kept ${file.name} offline" else "Couldn't keep ${file.name} offline"
            toasts.show(ToastMessage(text))
        }
    }

    fun remove(
        message: MailMessage,
        file: MailAttachment,
    ) {
        val offline = offline ?: return
        work {
            val removed = offline.remove(message, file)
            if (removed) kept[key(message, file)] = false
            val text = if (removed) "Removed ${file.name} from this device" else "Couldn't remove ${file.name}"
            toasts.show(ToastMessage(text))
        }
    }

    private fun key(
        message: MailMessage,
        file: MailAttachment,
    ) = "${message.location.accountId}/${file.blobId}/${file.name}"
}

private fun notOpened(
    file: MailAttachment,
    group: Any,
) = ToastMessage("Couldn't open ${file.name}", group = group)

private fun notSaved(files: List<MailAttachment>): String =
    if (files.size == 1) "Couldn't save ${files.single().name}" else "Couldn't save ${files.size} files"

/** [received] of [total] bytes in whole percent, at most 100. */
private fun percent(
    received: Long,
    total: Long,
): Int = (received * PERCENT / total).coerceAtMost(PERCENT).toInt()

private const val PERCENT = 100L
