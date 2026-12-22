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
 * account of its own. RFC 8620 allows that, and neither test server does it. A request that names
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
            OWNERS.values.distinct().mapNotNull { capability ->
                val real = primary[capability]?.jsonPrimitive?.content ?: return@mapNotNull null
                val account = accounts.getValue(real).jsonObject
                val own = account.getValue("accountCapabilities").jsonObject.filterKeys { it == capability }
                realIds[alias(capability) + real] = real
                Triple(
                    capability,
                    alias(capability) + real,
                    JsonObject(account + ("accountCapabilities" to JsonObject(own))),
                )
            }
        val moved = split.map { it.first }.toSet()
        val kept =
            accounts.mapValues { (_, account) ->
                val capabilities = account.jsonObject.getValue("accountCapabilities").jsonObject
                JsonObject(account.jsonObject + ("accountCapabilities" to JsonObject(capabilities - moved)))
            }
        return JsonObject(
            json +
                ("accounts" to JsonObject(kept + split.associate { it.second to it.third })) +
                ("primaryAccounts" to JsonObject(primary + split.associate { it.first to JsonPrimitive(it.second) })),
        )
    }

    private fun alias(capability: String): String = "only-${capability.substringAfterLast(':')}-"

    private companion object {
        /** The capability whose account a data type's methods belong in. */
        val OWNERS =
            mapOf(
                "Mailbox" to JmapCapability.MAIL,
                "Email" to JmapCapability.MAIL,
                "Thread" to JmapCapability.MAIL,
                "SearchSnippet" to JmapCapability.MAIL,
                "Identity" to JmapCapability.SUBMISSION,
                "EmailSubmission" to JmapCapability.SUBMISSION,
                "AddressBook" to JmapCapability.CONTACTS,
                "ContactCard" to JmapCapability.CONTACTS,
                "SieveScript" to JmapCapability.SIEVE,
            )
    }
}
