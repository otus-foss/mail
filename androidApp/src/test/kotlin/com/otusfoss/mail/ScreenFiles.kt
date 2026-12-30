package com.otusfoss.mail

import com.otusfoss.mail.core.files.SavedFiles
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.feature.read.domain.OfflineAttachments
import com.otusfoss.mail.feature.read.presentation.ReadFiles

/** Files that download at once and open while [works]; [opened] names each one, with its mail. */
internal class ScreenFiles :
    OfflineAttachments,
    SavedFiles {
    var works = true
    val opened = mutableListOf<Pair<String, String>>()
    private val fetched = mutableMapOf<String, String>()

    val read get() = ReadFiles(downloads = this, saved = this, printer = null)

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
        opened += fetched.getValue(file.name) to file.name
        return true
    }

    override suspend fun fetchForThumbnail(
        message: MailMessage,
        file: MailAttachment,
    ): StoredFile? = null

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

    override suspend fun save(file: StoredFile): Boolean = false
}
