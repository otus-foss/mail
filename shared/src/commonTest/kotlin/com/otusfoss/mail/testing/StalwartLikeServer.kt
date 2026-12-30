package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.login.JmapLogin
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CoroutineDispatcher

/** Ada's login at the mock server, which accepts her with the password `secret`. */
val ADA_LOGIN = JmapLogin("ada", "https://mail.example.org/.well-known/jmap", "ada@example.org", "Ada")

/** Basic auth for ada@example.org with the password "secret". */
const val ADA_SECRET_HEADER = "Basic YWRhQGV4YW1wbGUub3JnOnNlY3JldA=="

const val STALWART_SESSION = """
{"capabilities": {"urn:ietf:params:jmap:core": {}, "urn:ietf:params:jmap:mail": {}},
 "accounts": {"d333333": {"name": "ada@example.org", "isPersonal": true,
   "accountCapabilities": {"urn:ietf:params:jmap:mail": {}}}},
 "primaryAccounts": {"urn:ietf:params:jmap:mail": "d333333"},
 "username": "ada@example.org", "apiUrl": "/jmap/", "state": "s1"}
"""

/** [STALWART_SESSION] with submission on the session and the mail account, so it can send. */
val SUBMISSION_SESSION =
    STALWART_SESSION.replace(
        "\"urn:ietf:params:jmap:mail\": {}}",
        "\"urn:ietf:params:jmap:mail\": {}, \"urn:ietf:params:jmap:submission\": {}}",
    )

/** [STALWART_SESSION] with a blob download endpoint, which [stalwartLike] serves from its files. */
val DOWNLOAD_SESSION =
    STALWART_SESSION.replace(
        "\"state\": \"s1\"}",
        "\"state\": \"s1\", \"downloadUrl\": \"/download/{accountId}/{blobId}/{name}?type={type}\"}",
    )

/** [STALWART_SESSION] whose mail account also holds address books. */
const val MAIL_AND_CONTACTS_SESSION = """
{"capabilities": {"urn:ietf:params:jmap:core": {}, "urn:ietf:params:jmap:mail": {}, "urn:ietf:params:jmap:contacts": {}},
 "accounts": {"d333333": {"name": "ada@example.org", "isPersonal": true,
   "accountCapabilities": {"urn:ietf:params:jmap:mail": {}, "urn:ietf:params:jmap:contacts": {}}}},
 "primaryAccounts": {"urn:ietf:params:jmap:mail": "d333333", "urn:ietf:params:jmap:contacts": "d333333"},
 "username": "ada@example.org", "apiUrl": "/jmap/", "state": "s1"}
"""

/** The answer to the query and get of [body], for [count] cards from `c0@example.org` on. */
fun contactPage(
    body: String,
    count: Int,
): String {
    fun argument(name: String) =
        Regex("\"$name\":(\\d+)")
            .find(body)
            ?.groupValues
            ?.get(1)
            ?.toInt()
    val from = argument("position") ?: 0
    val cards =
        (from until minOf(count, from + checkNotNull(argument("limit"))))
            .joinToString { """{"id": "c$it", "emails": {"e": {"address": "c$it@example.org"}}}""" }
    return """{"methodResponses": [["ContactCard/query", {"ids": []}, "c0"],
        ["ContactCard/get", {"state": "c", "list": [$cards]}, "c1"]]}"""
}

/** A session whose only account holds contacts, so the login has no mail account. */
const val CONTACTS_ONLY_SESSION = """
{"capabilities": {"urn:ietf:params:jmap:core": {}, "urn:ietf:params:jmap:contacts": {}},
 "accounts": {"c1": {"name": "ada@example.org", "isPersonal": true,
   "accountCapabilities": {"urn:ietf:params:jmap:contacts": {}}}},
 "primaryAccounts": {"urn:ietf:params:jmap:contacts": "c1"},
 "username": "ada@example.org", "apiUrl": "/jmap/", "state": "s1"}
"""

/**
 * A mock server shaped like Stalwart: `/.well-known/jmap` answers with a relative 307, and the
 * session uses a relative apiUrl. [api] receives each API request body.
 */
fun stalwartLike(
    session: String = STALWART_SESSION,
    api: suspend (String) -> String = { error("unexpected API call: $it") },
): MockEngine = stalwartLike(session, emptyMap(), api)

/**
 * [stalwartLike] that also serves [files], by blob id, at [DOWNLOAD_SESSION]'s download URL. It
 * answers on [dispatcher], or on Ktor's IO threads without one. Each upload gets the
 * blob id [upload] gives its bytes; the server refuses one it gives none.
 */
fun stalwartLike(
    session: String,
    files: Map<String, ByteArray>,
    api: suspend (String) -> String,
    dispatcher: CoroutineDispatcher? = null,
    upload: (ByteArray) -> String? = { null },
): MockEngine = stalwartAnswering(session, files, dispatcher, upload) { HttpStatusCode.OK to api(it) }

/** [stalwartLike] whose API answers carry the HTTP status [api] gives with each body. */
fun stalwartAnswering(
    session: String = STALWART_SESSION,
    files: Map<String, ByteArray> = emptyMap(),
    dispatcher: CoroutineDispatcher? = null,
    upload: (ByteArray) -> String? = { null },
    api: suspend (String) -> Pair<HttpStatusCode, String>,
): MockEngine =
    MockEngine(
        MockEngineConfig().apply {
            this.dispatcher = dispatcher
            addHandler { request ->
                val path = request.url.encodedPath
                val signedIn = request.headers[HttpHeaders.Authorization] == ADA_SECRET_HEADER
                when {
                    !signedIn -> respond("", HttpStatusCode.Unauthorized)
                    path == "/.well-known/jmap" -> respond("", HttpStatusCode.TemporaryRedirect, SESSION_REDIRECT)
                    path == "/jmap/session" -> respond(session, HttpStatusCode.OK, JSON)
                    path == "/jmap/" -> answer(api((request.body as TextContent).text))
                    path.startsWith("/download/") -> download(files[path.split('/')[3]])
                    path.startsWith("/upload/") -> uploaded(upload(request.body.toByteArray()))
                    else -> respond("", HttpStatusCode.NotFound)
                }
            }
        },
    )

private val JSON = headersOf(HttpHeaders.ContentType, "application/json")
private val SESSION_REDIRECT = headersOf(HttpHeaders.Location, "/jmap/session")

private fun MockRequestHandleScope.answer(reply: Pair<HttpStatusCode, String>) =
    respond(reply.second, reply.first, JSON)

private fun MockRequestHandleScope.uploaded(blobId: String?) =
    if (blobId == null) {
        respond("", HttpStatusCode.NotFound)
    } else {
        respond("""{"blobId": "$blobId", "type": "", "size": 1}""", HttpStatusCode.OK, JSON)
    }

private fun MockRequestHandleScope.download(blob: ByteArray?) =
    if (blob == null) respond("", HttpStatusCode.NotFound) else respond(blob, HttpStatusCode.OK)
