package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapCapability
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer

/**
 * Makes a server that serves every capability from one account look like one that keeps each in an
 * account of its own. RFC 8620 allows that, and no test server does it. A request that names
 * another capability's account for a method reaches the server as an account that does not exist,
 * and is listed in [wrong].
 */
internal class SplitAccounts : Interceptor {
    private val realIds = mutableMapOf<String, String>()
    val wrong = mutableListOf<String>()

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(toServer(chain.request()))
        val type = response.body.contentType()
        if (type?.subtype != "json") return response
        val json = Json.parseToJsonElement(response.body.string()).jsonObject
        val answered =
            when {
                "primaryAccounts" in json -> splitSession(json)
                "methodResponses" in json -> withAliases(json)
                else -> json
            }
        return response.newBuilder().body(answered.toString().toResponseBody(type)).build()
    }

    /** Puts the real account ids back into the URL and the method calls. */
    private fun toServer(request: Request): Request {
        val path = realIds.entries.fold(request.url.toString()) { url, (alias, real) -> url.replace(alias, real) }
        val builder = request.newBuilder().url(path)
        val body = request.body ?: return builder.build()
        if (body.contentType()?.subtype != "json") return builder.build()
        val json = Json.parseToJsonElement(Buffer().also(body::writeTo).readUtf8()).jsonObject
        val calls = json["methodCalls"] as? JsonArray ?: return builder.build()
        val sent = JsonObject(json + ("methodCalls" to JsonArray(calls.map(::withRealAccount))))
        return builder.method(request.method, sent.toString().toRequestBody("application/json".toMediaType())).build()
    }

    private fun withRealAccount(call: JsonElement): JsonElement {
        val (name, arguments, callId) = call.jsonArray
        val accountId = arguments.jsonObject["accountId"]?.jsonPrimitive?.content ?: return call
        val capability = OWNERS[name.jsonPrimitive.content.substringBefore('/')]
        val expected = capability?.let(::alias)
        val real = realIds[accountId]
        val sent =
            if (real != null && (expected == null || accountId.startsWith(expected))) {
                real
            } else {
                wrong += "${name.jsonPrimitive.content} named $accountId"
                "not-this-account"
            }
        return JsonArray(listOf(name, JsonObject(arguments.jsonObject + ("accountId" to JsonPrimitive(sent))), callId))
    }

    private fun withAliases(json: JsonObject): JsonObject {
        val responses =
            json.getValue("methodResponses").jsonArray.map { response ->
                val (name, arguments, callId) = response.jsonArray
                val real = arguments.jsonObject["accountId"]?.jsonPrimitive?.content
                val capability = OWNERS[name.jsonPrimitive.content.substringBefore('/')]
                if (real == null || capability == null) return@map response
                val renamed = arguments.jsonObject + ("accountId" to JsonPrimitive(alias(capability) + real))
                JsonArray(listOf(name, JsonObject(renamed), callId))
            }
        return JsonObject(json + ("methodResponses" to JsonArray(responses)))
    }

    private fun splitSession(json: JsonObject): JsonObject {
        val accounts = json.getValue("accounts").jsonObject
        val primary = json.getValue("primaryAccounts").jsonObject
        val split =
            OWNERS.values.distinct().mapNotNull { owner ->
                val real = primary[owner]?.jsonPrimitive?.content ?: return@mapNotNull null
                realIds[alias(owner) + real] = real
                owner to alias(owner) + real
            }
        val moved = split.flatMap { heldWith(it.first) }.toSet()
        val own =
            split.associate { (owner, id) ->
                id to withCapabilities(accounts.getValue(realIds.getValue(id))) { it in heldWith(owner) }
            }
        val kept = accounts.mapValues { (_, account) -> withCapabilities(account) { it !in moved } }
        val primaries = split.flatMap { (owner, id) -> heldWith(owner).map { it to JsonPrimitive(id) } }
        return JsonObject(
            json +
                ("accounts" to JsonObject(kept + own)) +
                ("primaryAccounts" to JsonObject(primary + primaries)),
        )
    }

    private fun withCapabilities(
        account: JsonElement,
        keep: (String) -> Boolean,
    ): JsonObject {
        val capabilities = account.jsonObject.getValue("accountCapabilities").jsonObject
        return JsonObject(account.jsonObject + ("accountCapabilities" to JsonObject(capabilities.filterKeys(keep))))
    }

    /** Identities and submissions live in the account that holds the mail (RFC 8621, section 7). */
    private fun heldWith(owner: String): Set<String> =
        if (owner == JmapCapability.MAIL) setOf(owner, JmapCapability.SUBMISSION) else setOf(owner)

    private fun alias(capability: String): String = "only-${capability.substringAfterLast(':')}-"

    private companion object {
        /** The capability whose account a data type's methods belong in. */
        val OWNERS =
            mapOf(
                "Mailbox" to JmapCapability.MAIL,
                "Email" to JmapCapability.MAIL,
                "Thread" to JmapCapability.MAIL,
                "SearchSnippet" to JmapCapability.MAIL,
                "Identity" to JmapCapability.MAIL,
                "EmailSubmission" to JmapCapability.MAIL,
                "AddressBook" to JmapCapability.CONTACTS,
                "ContactCard" to JmapCapability.CONTACTS,
                "SieveScript" to JmapCapability.SIEVE,
            )
    }
}
