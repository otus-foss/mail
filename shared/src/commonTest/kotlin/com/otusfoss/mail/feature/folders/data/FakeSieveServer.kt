package com.otusfoss.mail.feature.folders.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import com.otusfoss.mail.testing.ADA_SECRET_HEADER
import com.otusfoss.mail.testing.UNCHANGED_MAILBOXES
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf

/** A server with Sieve scripts for Ada, and the folder rules repository on it. */
internal class FakeSieveServer {
    private val login = JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada")
    val calls = mutableListOf<String>()
    var uploaded = ""

    /**
     * [scripts] answers `SieveScript/get`, [stored] is each script's text,
     * [validation] is the validate error, and [set] is the response to `SieveScript/set`.
     */
    fun repository(
        session: String = session(),
        scripts: String = "[]",
        stored: String = "",
        validation: String = "null",
        set: String = setReply("""{"newState": "s2", "created": {"rules": {"id": "S9"}}}"""),
    ): JmapFolderRuleRepository {
        val json = headersOf(HttpHeaders.ContentType, "application/json")
        val sieve = headersOf(HttpHeaders.ContentType, "application/sieve")
        val engine =
            MockEngine { request ->
                check(request.headers[HttpHeaders.Authorization] == ADA_SECRET_HEADER)
                when (request.url.encodedPath) {
                    "/jmap/session" -> {
                        respond(session, HttpStatusCode.OK, json)
                    }

                    "/download/B1" -> {
                        respond(stored, HttpStatusCode.OK, sieve)
                    }

                    "/upload/d1/" -> {
                        uploaded = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                        respond(UPLOADED, HttpStatusCode.OK, json)
                    }

                    else -> {
                        val body = (request.body as TextContent).text
                        calls += body
                        val reply =
                            when {
                                "SieveScript/get" in body -> scriptsReply(scripts)
                                "SieveScript/validate" in body -> validateReply(validation)
                                "SieveScript/set" in body -> set
                                "Mailbox/changes" in body -> UNCHANGED_MAILBOXES
                                "Mailbox/get" in body -> """["Mailbox/get", {"state": "m", "list": $MAILBOXES}, "c0"]"""
                                else -> error("Unexpected call: $body")
                            }
                        respond("""{"methodResponses": [$reply]}""", HttpStatusCode.OK, json)
                    }
                }
            }
        val store = InMemoryLoginStore().apply { save(login, "secret") }
        val connections = JmapConnections(JmapClient(engine), store)
        val cache = InMemoryMailCache()
        return JmapFolderRuleRepository(
            connections,
            Mailboxes(cache),
            EmailChangeQueue(connections, cache, store = null),
            cache,
        ) { "+0200" }
    }

    fun setReply(arguments: String) = """["SieveScript/set", $arguments, "c0"]"""

    fun session(
        sieve: Boolean = true,
        extensions: String = """["fileinto", "mailboxid"]""",
    ): String {
        val capability = if (sieve) """, "urn:ietf:params:jmap:sieve": {"sieveExtensions": $extensions}""" else ""
        return """{"capabilities": {"urn:ietf:params:jmap:core": {}, "urn:ietf:params:jmap:mail": {},
            "urn:ietf:params:jmap:sieve": {}},
            "accounts": {"d1": {"name": "Ada", "accountCapabilities": {"urn:ietf:params:jmap:mail": {}$capability}}},
            "primaryAccounts": {"urn:ietf:params:jmap:mail": "d1"}, "username": "ada@example.org",
            "apiUrl": "/jmap/", "downloadUrl": "/download/{blobId}", "uploadUrl": "/upload/{accountId}/"}"""
    }

    private fun scriptsReply(list: String) = """["SieveScript/get", {"state": "s1", "list": $list}, "c0"]"""

    private fun validateReply(error: String) = """["SieveScript/validate", {"error": $error}, "c0"]"""

    private companion object {
        const val UPLOADED = """{"blobId": "U1", "type": "application/sieve", "size": 1}"""
        const val MAILBOXES =
            """[{"id": "I", "name": "Inbox", "role": "inbox"}, {"id": "A", "name": "Archive", "role": "archive"},
            {"id": "P", "name": "Projects", "parentId": "C"}, {"id": "C", "name": "Clients"}]"""
    }
}
