package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A fake server for Ada's drafts, which keeps the type of each upload and the body of each create. */
internal class DraftServer {
    val uploads = mutableListOf<String>()
    val created = mutableListOf<String>()

    val drafts = composeMail(JmapConnections(JmapClient(engine()), adaLogins())).drafts

    /** The Email of the last save, as its request wrote it. */
    private val email: JsonObject get() = onlyCall(created.last()).path("create", "draft")

    /** The HTML of the last save. */
    val html: String
        get() =
            email
                .path("bodyValues", "html")
                .getValue("value")
                .jsonPrimitive.content

    /** The parts of the last save besides its text and HTML, in order. */
    val parts: List<EmailBodyPart>
        get() =
            email["bodyStructure"]
                ?.jsonObject
                ?.leaves()
                .orEmpty()
                .filter { "blobId" in it }
                .map { part ->
                    EmailBodyPart(
                        type = part.text("type"),
                        name = part.text("name"),
                        blobId = part.text("blobId"),
                        cid = part.text("cid"),
                        disposition = part.text("disposition"),
                    )
                }

    /** The last save as `Email/get` returns it. */
    fun stored(): EmailObject =
        EmailObject(
            id = "e9",
            receivedAt = "2026-11-10T10:00:00Z",
            textBody = listOf(EmailBodyPart(partId = "text", type = "text/plain")),
            htmlBody = listOf(EmailBodyPart(partId = "html", type = "text/html")),
            attachments = parts,
            bodyValues =
                email.path("bodyValues").mapValues { (_, value) ->
                    EmailBodyValue(
                        value.jsonObject
                            .getValue("value")
                            .jsonPrimitive.content,
                    )
                },
        )

    private fun engine(): MockEngine {
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        return MockEngine { request ->
            check(request.headers[HttpHeaders.Authorization] == ADA_SECRET_HEADER)
            val answer =
                when (request.url.encodedPath) {
                    "/.well-known/jmap" -> SESSION
                    "/upload/d1/" -> uploaded(request.body.contentType.toString())
                    else -> answer((request.body as TextContent).text)
                }
            respond(answer, HttpStatusCode.OK, json)
        }
    }

    private fun uploaded(type: String): String {
        uploads += type
        return """{"blobId": "B${uploads.size}", "type": "", "size": 3}"""
    }

    /** The last save's blob ids as `Email/get` lists them, unchanged, as a server that names files by content does. */
    private fun storedFiles(): String {
        val files = parts.joinToString { """{"blobId": "${it.blobId}"}""" }
        val email = """{"id": "e9", "receivedAt": "2026-11-10T10:00:00Z", "attachments": [$files]}"""
        return """{"methodResponses": [["Email/get", {"state": "e2", "list": [$email]}, "c0"]]}"""
    }

    private fun answer(body: String): String =
        when {
            "Mailbox/get" in body -> FOLDERS
            "\"create\"" in body -> CREATED.also { created += body }
            "\"destroy\"" in body -> DESTROYED
            "Email/get" in body -> storedFiles()
            else -> error("Unexpected call: $body")
        }

    private companion object {
        const val FOLDERS =
            """{"methodResponses": [["Mailbox/get", {"state": "m", "list": [{"id": "dr", "role": "drafts"}]}, "c0"]]}"""
        const val CREATED =
            """{"methodResponses": [["Email/set", {"newState": "e2", "created": {"draft": {"id": "e9"}}}, "c0"]]}"""
        const val DESTROYED =
            """{"methodResponses": [["Email/set", {"newState": "e3", "destroyed": ["e9"]}, "c0"]]}"""
        const val SESSION = """{"capabilities": {"urn:ietf:params:jmap:core": {}, "urn:ietf:params:jmap:mail": {}},
            "accounts": {"d1": {"name": "Ada", "accountCapabilities": {"urn:ietf:params:jmap:mail": {}}}},
            "primaryAccounts": {"urn:ietf:params:jmap:mail": "d1"}, "username": "ada@example.org",
            "apiUrl": "/jmap/", "downloadUrl": "/download/{blobId}", "uploadUrl": "/upload/{accountId}/",
            "state": "s1"}"""
    }
}

/** The parts of this body structure that hold no others, in order. */
private fun JsonObject.leaves(): List<JsonObject> =
    this["subParts"]?.jsonArray?.flatMap { it.jsonObject.leaves() } ?: listOf(this)

private fun JsonObject.text(key: String): String? = this[key]?.jsonPrimitive?.content
