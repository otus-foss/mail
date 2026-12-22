package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.messages.domain.AttachmentBlob
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.DraftAttachment
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.answerEach
import com.otusfoss.mail.testing.composeMail
import com.otusfoss.mail.testing.mailboxChanges
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Saving and sending a draft whose files the server names by the stored copy they are in. */
class DraftFilesTest {
    private val server = CopyNamingServer()
    private val mail = composeMail(adaConnections(SUBMISSION_SESSION, api = server::answer))
    private val opened =
        Draft(
            accountId = "ada",
            from = MailSender("Ada Lovelace", "ada@example.org"),
            to = listOf(MailSender("grace@example.org", "grace@example.org")),
            body = "See attached.",
            emailId = "opened",
            attachments =
                listOf("opened/0", "opened/1").map {
                    DraftAttachment(it, "$it.pdf", "application/pdf", 10, AttachmentBlob("ada", it))
                },
        )

    @Test
    fun aReopenedDraftSavesAgainAndAgainAndThenSends() =
        runTest {
            val first = mail.drafts.save(opened).getOrThrow()
            val second = mail.drafts.save(opened.copy(body = "Two", emailId = first)).getOrThrow()
            val third = mail.drafts.save(opened.copy(body = "Three", emailId = second)).getOrThrow()
            assertEquals(mapOf(third to listOf("$second/0", "$second/1")), server.copies)
            assertTrue(mail.sender.send(opened.copy(emailId = third), answered = null, SendTime.Now).isSuccess)
        }

    @Test
    fun aCopyDeletedElsewhereDoesNotStopASaveOfAFileUploadedHere() =
        runTest {
            server.uploads += listOf("opened/0", "opened/1")
            val first = mail.drafts.save(opened.copy(emailId = null)).getOrThrow()
            server.copies -= first
            assertTrue(mail.drafts.save(opened.copy(body = "Two", emailId = first)).isSuccess)
        }

    @Test
    fun theOldCopyStaysWhileTheServerHasNotSaidWhereTheFilesAre() =
        runTest {
            server.refusesReads = true
            val first = mail.drafts.save(opened).getOrThrow()
            assertEquals(setOf("opened", first), server.copies.keys)
            server.refusesReads = false
            assertTrue(mail.drafts.save(opened.copy(body = "Two", emailId = first)).isSuccess)
        }
}

/** Names a file by its place in the [copies] that hold it, and forgets the name with the copy, as Stalwart does. */
private class CopyNamingServer {
    /** The blob ids each stored copy was made of, by its id. */
    val copies = mutableMapOf("opened" to listOf("u1", "u2"))
    val uploads = mutableSetOf<String>()
    var refusesReads = false
    private var stored = 0

    fun answer(body: String): String =
        answerEach(body) { method, arguments, _ ->
            when (method) {
                "Mailbox/get" -> """{"state": "m", "list": [$FOLDERS]}"""
                "Mailbox/changes" -> mailboxChanges(arguments).toString()
                "Identity/get" -> """{"state": "i", "list": [{"id": "i1", "email": "ada@example.org"}]}"""
                "EmailSubmission/set" -> """{"newState": "s", "created": {"send": {"id": "s1"}}}"""
                "Email/get" -> get(arguments)
                "Email/set" -> set(arguments)
                else -> error("Unexpected call: $method")
            }
        }

    private fun get(arguments: JsonObject): String {
        if (refusesReads) throw IOException("The network is down")
        val id =
            arguments
                .getValue("ids")
                .jsonArray
                .single()
                .jsonPrimitive.content
        val parts = copies[id].orEmpty().indices.joinToString { """{"blobId": "$id/$it"}""" }
        val email = """{"id": "$id", "receivedAt": "2026-10-31T12:00:00Z", "attachments": [$parts]}"""
        return """{"state": "e", "list": [${email.takeIf { id in copies }.orEmpty()}]}"""
    }

    private fun set(arguments: JsonObject): String {
        arguments["destroy"]?.jsonArray?.forEach { copies -= it.jsonPrimitive.content }
        val email = arguments["create"]?.jsonObject?.get("draft") ?: return """{"newState": "e"}"""
        val named = copies.flatMap { (id, files) -> files.indices.map { "$id/$it" } } + uploads
        val files = blobId.findAll(email.toString()).map { it.groupValues[1] }.toList()
        if (!named.containsAll(files)) return """{"newState": "e", "notCreated": {"draft": {"type": "blobNotFound"}}}"""
        val id = "copy${++stored}"
        copies[id] = files
        return """{"newState": "e", "created": {"draft": {"id": "$id"}}}"""
    }

    private companion object {
        const val FOLDERS = """{"id": "dr", "role": "drafts"}, {"id": "se", "role": "sent"}"""
        val blobId = Regex(""""blobId":"([^"]+)"""")
    }
}
