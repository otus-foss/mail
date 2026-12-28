package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.files.GrowingFile
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation

internal val report = MailAttachment("report.pdf", "application/pdf", 10, "b-report")
internal val photo = MailAttachment("photo.jpg", "image/jpeg", 6, "b-photo")
internal val notes = MailAttachment("notes.txt", "text/plain", 7, "b-notes")
internal val slides = MailAttachment("slides.key", "application/octet-stream", 8, "b-slides")
internal val unsized = MailAttachment("photo.png", "image/png", 0, "b-unsized")
internal val ada = message("ada")
internal val bob = message("bob")

private fun message(login: String) =
    MailMessage(
        "$login/m1",
        MailSender("Grace", "grace@example.org"),
        "Files",
        "",
        ReceivedAt("2026-11-04", "09:00"),
        MailLocation("Inbox", login, mailboxRole = MailboxRole.Inbox),
    )

/** Sends each file's bytes in pieces of four, after the ones there already; see each switch. */
internal class FakeAttachmentServer : AttachmentStream {
    var streams = 0

    /** Where each stream started. */
    val starts = mutableListOf<Long>()
    var failing = false
    var stall = false
    var extra = 0
    var gate: CompletableDeferred<Unit>? = null

    /** How many pieces go through before the connection breaks. */
    var breaksAfter = Int.MAX_VALUE

    /** Whether the server sends the whole file however much is there. */
    var ignoresRanges = false

    fun bytes(file: MailAttachment) = ByteArray(file.size.toInt()) { it.toByte() }

    override suspend fun stream(
        message: MailMessage,
        file: MailAttachment,
        into: GrowingFile,
    ): Boolean {
        streams += 1
        gate?.await()
        if (failing) return false
        if (ignoresRanges) into.restart()
        starts += into.bytes
        val pieces = bytes(file).let { it.copyOf(it.size + extra) }.drop(into.bytes.toInt()).chunked(PIECE)
        pieces.take(breaksAfter).forEach { piece ->
            into.append(piece.toByteArray())
            if (stall) awaitCancellation()
        }
        return pieces.size <= breaksAfter
    }

    private companion object {
        const val PIECE = 4
    }
}
