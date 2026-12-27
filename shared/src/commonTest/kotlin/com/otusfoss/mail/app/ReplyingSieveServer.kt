package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.answerEach
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Ada's server, which like Stalwart 1.2 runs one script at a time: turning the reply on makes its
 * own script the running one, unless the one that runs includes `managed`.
 */
internal class ReplyingSieveServer {
    class Script(
        val name: String,
        var text: String,
    )

    val scripts = mutableMapOf<String, Script>()
    var running: String? = null
    val reply = mutableMapOf<String, JsonElement>("isEnabled" to JsonPrimitive(false))

    /** Each change the server got, in order, such as `store rules` or `reply on`. */
    val changes = mutableListOf<String>()

    /** The Sieve extensions the account lists; null leaves Sieve out of the session. */
    var extensions: List<String>? = listOf("fileinto", "mailboxid", "include")
    var canReply = true

    /** The script the server makes of the reply; servers before Stalwart 1.2 name it `vacation`. */
    var replyScript = "managed"

    /** Stops the rules although their script includes `managed`, as often as this counts. */
    var stopsAnyway = 0
    var refusesReply = false

    /** Runs before a `SieveScript/set` is answered, such as to change the scripts on another device. */
    var beforeStore: () -> Unit = {}

    /** Runs once the reply was turned on, such as to start another app's script. */
    var afterReplyOn: () -> Unit = {}
    private var state = 1
    private var uploaded = ""

    fun addRules(text: String) {
        scripts[RULES] = Script("Otus Mail", text)
        running = RULES
    }

    /** Counts as a change made by another device. */
    fun changedElsewhere() {
        state++
    }

    fun connections(): JmapConnections {
        val engine =
            MockEngine { request ->
                val path = request.url.encodedPath
                when {
                    path == "/.well-known/jmap" -> {
                        respond(session(), HttpStatusCode.OK, JSON)
                    }

                    path.startsWith("/download/") -> {
                        respond(scripts.getValue(path.substringAfterLast('/')).text, HttpStatusCode.OK)
                    }

                    path.startsWith("/upload/") -> {
                        uploaded = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
                        respond("""{"blobId": "U", "type": "application/sieve", "size": 1}""", HttpStatusCode.OK, JSON)
                    }

                    else -> {
                        val body = (request.body as TextContent).text
                        val answer = answerEach(body) { method, arguments, _ -> answer(method, arguments) }
                        respond(answer, HttpStatusCode.OK, JSON)
                    }
                }
            }
        return JmapConnections(JmapClient(engine), InMemoryLoginStore().apply { save(ADA_LOGIN, "secret") })
    }

    private fun answer(
        method: String,
        arguments: JsonObject,
    ): String =
        when (method) {
            "SieveScript/get" -> scriptList()

            "SieveScript/validate" -> """{"error": null}"""

            "SieveScript/set" -> storeScript(arguments)

            "Mailbox/get" -> """{"state": "m", "list": [{"id": "I", "name": "Inbox", "role": "inbox"}]}"""

            "Mailbox/changes" -> """{"oldState": "m", "newState": "m", "created": [], "updated": [], "destroyed": []}"""

            "VacationResponse/get" -> """{"state": "v", "list": [${JsonObject(
                reply + ("id" to JsonPrimitive("singleton")),
            )}]}"""

            "VacationResponse/set" -> setReply(arguments)

            else -> error("Unexpected $method")
        }

    private fun scriptList(): String {
        val list =
            scripts.map { (id, script) ->
                """{"id": "$id", "name": "${script.name}", "blobId": "$id", "isActive": ${id == running}}"""
            }
        return """{"state": "s$state", "list": $list}"""
    }

    private fun storeScript(arguments: JsonObject): String {
        beforeStore()
        val expected = arguments["ifInState"]?.jsonPrimitive?.contentOrNull
        val updates = (arguments["update"] as? JsonObject)?.keys.orEmpty()
        if (expected != null && expected != "s$state") {
            val refused = updates.joinToString { """"$it": {"type": "stateMismatch"}""" }
            return """{"newState": "s$state", "notUpdated": {$refused}}"""
        }
        updates.forEach {
            scripts.getValue(it).text = uploaded
            changes += "store $it"
        }
        arguments["onSuccessActivateScript"]?.jsonPrimitive?.content?.let {
            running = it
            changes += "run $it"
        }
        state++
        return """{"newState": "s$state", "updated": {${updates.joinToString { """"$it": null""" }}}}"""
    }

    private fun setReply(arguments: JsonObject): String {
        val patch =
            arguments
                .getValue("update")
                .jsonObject
                .getValue("singleton")
                .jsonObject
        if (refusesReply) return """{"newState": "v1", "notUpdated": {"singleton": {"type": "forbidden"}}}"""
        reply += patch
        val on = reply["isEnabled"] == JsonPrimitive(true)
        changes += if (on) "reply on" else "reply off"
        if (on) {
            replyTurnedOn()
            afterReplyOn()
        } else if (running == REPLY) {
            running = null
        }
        state++
        return """{"newState": "v2", "updated": {"singleton": null}}"""
    }

    private fun replyTurnedOn() {
        scripts.getOrPut(REPLY) { Script(replyScript, "") }
        val included = "include :personal :once :optional \"managed\";" in scripts[running]?.text.orEmpty()
        if (included && replyScript == "managed" && stopsAnyway == 0) return
        if (stopsAnyway > 0) stopsAnyway--
        running = REPLY
    }

    private fun session(): String {
        val sieve = extensions?.let { list -> SIEVE + """{"sieveExtensions": ${list.map { "\"$it\"" }}}""" }
        val vacation = VACATION.takeIf { canReply }
        val capabilities = listOfNotNull("""$MAIL {}""", sieve, vacation?.let { "$it {}" }).joinToString()
        return """{"capabilities": {"urn:ietf:params:jmap:core": {}, $MAIL {}, $SIEVE {}, $VACATION {}},
            "accounts": {"d1": {"name": "Ada", "accountCapabilities": {$capabilities}}},
            "primaryAccounts": {$MAIL "d1"}, "username": "ada@example.org", "apiUrl": "/jmap/",
            "downloadUrl": "/download/{blobId}", "uploadUrl": "/upload/{accountId}/", "state": "x"}"""
    }

    companion object {
        const val RULES = "rules"
        const val REPLY = "reply"
        private const val MAIL = "\"urn:ietf:params:jmap:mail\":"
        private const val SIEVE = "\"urn:ietf:params:jmap:sieve\":"
        private const val VACATION = "\"urn:ietf:params:jmap:vacationresponse\":"
        private val JSON = headersOf(HttpHeaders.ContentType, "application/json")

        /** The text of the reply's property [name], or null. */
        fun ReplyingSieveServer.text(name: String): String? =
            (reply[name] ?: Json.parseToJsonElement("null")).jsonPrimitive.contentOrNull
    }
}
