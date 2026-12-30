package com.otusfoss.mail

import com.otusfoss.mail.core.files.SaveOutcome
import com.otusfoss.mail.core.files.SavedFiles
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import com.otusfoss.mail.feature.read.presentation.ReadFiles

/**
 * Files that download at once while [works]. PDFs and images show in the app's viewer through
 * [pages]. [opened] names each file another app opened, with its mail, and [saved] each file saved,
 * which goes where [outcome] says.
 */
internal class ScreenFiles :
    OfflineAttachments,
    SavedFiles {
    var works = true
    var opens = true
    var outcome = SaveOutcome.Downloads
    val opened = mutableListOf<Pair<String, String>>()
    val saved = mutableListOf<String>()
    val pages = ScreenPages()
    private val fetched = mutableMapOf<String, String>()

    val read get() = ReadFiles(downloads = this, saved = this, printer = null, paged = pages)

    /** Each file the viewer read, with its mail. */
    val viewed get() = pages.opened.map { fetched.getValue(it) to it }

    override suspend fun fetch(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredFile? {
        if (!works) return null
        fetched[file.name] = message.emailId
        return StoredFile(file.name, file.name, file.type, file.size, kept = false)
    }

    override suspend fun open(file: StoredFile): Boolean {
        if (!opens) return false
        opened += fetched.getValue(file.name) to file.name
        return true
    }

    override suspend fun bytes(
        message: MailMessage,
        file: MailAttachment,
    ): ByteArray? = null

    override suspend fun isKept(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = false

    override suspend fun keep(
        message: MailMessage,
        file: MailAttachment,
        progress: (Long) -> Unit,
    ): StoredFile? = null

    override suspend fun remove(
        message: MailMessage,
        file: MailAttachment,
    ): Boolean = false

    override suspend fun save(
        name: String,
        type: String,
        bytes: ByteArray,
    ): Boolean = false

    override suspend fun save(file: StoredFile): SaveOutcome {
        saved += file.name
        return outcome
    }
}
