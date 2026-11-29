package com.otusfoss.mail.testing

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** One method call of a JMAP request. */
internal data class MethodCall(
    val name: String,
    val arguments: JsonObject,
)

/** Each method call of a JMAP request [body]. */
internal fun callsIn(body: String): List<MethodCall> =
    Json
        .parseToJsonElement(body)
        .jsonObject
        .getValue("methodCalls")
        .jsonArray
        .map { it.jsonArray }
        .map { MethodCall(it[0].jsonPrimitive.content, it[1].jsonObject) }

/** The arguments of the one method call of a JMAP request [body]. */
internal fun onlyCall(body: String): JsonObject = callsIn(body).single().arguments

/** The object that [keys] lead to, one nested object at a time. */
internal fun JsonObject.path(vararg keys: String): JsonObject =
    keys.fold(this) { json, key -> json.getValue(key).jsonObject }

/**
 * The response to a JMAP request [body] that answers each method call with the arguments [answer]
 * gives for its name, arguments and call id.
 */
internal fun answerEach(
    body: String,
    answer: (method: String, arguments: JsonObject, id: JsonElement) -> String,
): String {
    val responses =
        Json.parseToJsonElement(body).jsonObject.getValue("methodCalls").jsonArray.map { call ->
            val (name, arguments, id) = call.jsonArray
            val method = name.jsonPrimitive.content
            """["$method", ${answer(method, arguments.jsonObject, id)}, $id]"""
        }
    return """{"methodResponses": [${responses.joinToString()}]}"""
}
