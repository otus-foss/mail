package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.mutableStateMapOf
import com.otusfoss.core.designsystem.shared.controls.elements.UiAction
import com.otusfoss.core.designsystem.shared.feedback.components.ToastMessage
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.motion.Motion
import com.otusfoss.core.designsystem.theme.motion.MotionSpeed
import com.otusfoss.mail.core.files.SaveOutcome
import com.otusfoss.mail.core.files.SavedFiles
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.settings.presentation.label
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/**
 * Opens, saves, and keeps a page's files. Each goes to the device first; while one downloads, a
 * toast shows how far it is, and its Cancel stops the download. A PDF or image then opens in
 * [view], the app's own viewer, and any other file in another app. After a file opens, its toast
 * offers to keep it offline, or to remove a kept copy. Work runs through [work], in the
 * process's scope, so it finishes after the page closes. A file whose page has [left] by then, or
 * one the user has opened another file after, does not open over what they do now: its toast
 * offers to open it instead. A second tap on something that still runs, or just ran, does nothing.
 */
internal class AttachmentTransfers(
    private val offline: OfflineAttachments?,
    private val saved: SavedFiles?,
    private val toasts: ToastState,
    private val work: (suspend () -> Unit) -> Unit,
    private val view: ((ViewedFile) -> Unit)?,
) {
    private val kept = mutableStateMapOf<String, Boolean>()
    private val once = TapGuard(work)

    /** The file the user asked to open last. */
    private var wanted: String? = null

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

    /** [file]'s bytes for a thumbnail; null when it cannot be had. */
    suspend fun bytes(
        message: MailMessage,
        file: MailAttachment,
    ): ByteArray? = offline?.bytes(message, file)

    fun open(
        message: MailMessage,
        file: MailAttachment,
    ) {
        val saved = saved ?: return
        val key = key(message, file)
        wanted = key
        once.launch("open" to key) {
            val group = Any()
            val stored = download(message, listOf(file), "Downloading ${file.name}", group).single()
            if (stored == null) return@launch toasts.show(ToastMessage("Couldn't download ${file.name}", group = group))
            val open =
                suspend {
                    // A page that has left has no mail to show the viewer over.
                    val viewer = view.takeIf { !left && file.viewable() }
                    val shown =
                        if (viewer == null) {
                            saved.open(stored)
                        } else {
                            viewer(ViewedFile(message.id, file, stored))
                            true
                        }
                    toasts.show(if (shown) opened(message, file, stored, group) else notOpened(file, group))
                }
            if (left || wanted != key) {
                toasts.show(ToastMessage("Downloaded ${file.name}", UiAction("Open") { work(open) }, group))
            } else {
                open()
            }
        }
    }

    /** Opens the [stored] copy of the viewer's [file] in another app. */
    fun openInApp(
        file: MailAttachment,
        stored: StoredFile,
    ) {
        val saved = saved ?: return
        once.launch("app" to stored.path) {
            if (!saved.open(stored)) toasts.show(notOpened(file, Any()))
        }
    }

    fun save(
        message: MailMessage,
        files: List<MailAttachment>,
    ) {
        val saved = saved ?: return
        // A download can take a while, so the tap answers at once and the outcome replaces it.
        val group = Any()
        val saving = if (files.size == 1) "Saving ${files.single().name}" else "Saving ${files.size} files"
        once.launch(
            "save" to files.map { key(message, it) },
            start = { toasts.show(ToastMessage("$saving…", group = group, sticky = true)) },
        ) {
            val stored = download(message, files, saving, group)
            val outcomes = stored.map { file -> file?.let { saved.save(it) } ?: SaveOutcome.Failed }
            val text = savedText(files, outcomes)
            if (text == null) toasts.dismiss(group) else toasts.show(ToastMessage(text, group = group))
        }
    }

    /**
     * Each of [files] on the device, in order, or null for one that failed. Once bytes arrive, a
     * sticky toast in [group] shows [label] with the share received of all of them; its Cancel
     * stops the downloads, and this throws the cancellation to the caller.
     */
    private suspend fun download(
        message: MailMessage,
        files: List<MailAttachment>,
        label: String,
        group: Any,
    ): List<StoredFile?> {
        val offline = offline ?: return files.map { null }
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
            val stored =
                buildList {
                    for (file in files) {
                        add(offline.fetch(message, file) { received.value = done + it })
                        done += file.size
                    }
                }
            shown.cancel()
            stored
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
}

/** Runs one task at a time for each key. */
private class TapGuard(
    private val work: (suspend () -> Unit) -> Unit,
) {
    private val running = mutableSetOf<Any>()

    /**
     * Runs [task], after [start], unless the same [key] still runs or ran a moment ago, so a double
     * tap does it once.
     */
    fun launch(
        key: Any,
        start: () -> Unit = {},
        task: suspend () -> Unit,
    ) {
        if (!running.add(key)) return
        start()
        work {
            try {
                task()
                delay(Motion.millis(MotionSpeed.Normal).toLong())
            } finally {
                running.remove(key)
            }
        }
    }
}

private fun key(
    message: MailMessage,
    file: MailAttachment,
) = "${message.location.accountId}/${file.blobId}/${file.name}"

/** What a save of [files] with these [outcomes] says; null when the user canceled it. */
private fun savedText(
    files: List<MailAttachment>,
    outcomes: List<SaveOutcome>,
): String? {
    val failed = files.zip(outcomes).filter { it.second == SaveOutcome.Failed }.map { it.first }
    return when {
        failed.size == 1 -> "Couldn't save ${failed.single().name}"
        failed.size > 1 -> "Couldn't save ${failed.size} files"
        SaveOutcome.ChosenPlace in outcomes -> "Saved"
        SaveOutcome.Downloads in outcomes -> "Saved to Downloads"
        else -> null
    }
}

private fun notOpened(
    file: MailAttachment,
    group: Any,
) = ToastMessage("Couldn't open ${file.name}", group = group)

/** [received] of [total] bytes in whole percent, at most 100. */
private fun percent(
    received: Long,
    total: Long,
): Int = (received * PERCENT / total).coerceAtMost(PERCENT).toInt()

private const val PERCENT = 100L
