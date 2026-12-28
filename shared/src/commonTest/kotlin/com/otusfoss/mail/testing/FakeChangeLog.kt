package com.otusfoss.mail.testing

import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonPrimitive

/**
 * A server where [size] mails, `m1` to the newest, arrived since the state `s0`. It names at most
 * [cap] of them a page of `Email/changes` and refuses to be asked for more than [refusesOver].
 */
internal class FakeChangeLog(
    private val size: Int,
    private val cap: Int = Int.MAX_VALUE,
    private val refusesOver: Int = Int.MAX_VALUE,
    private val refusal: String = "invalidArguments",
) {
    /** The `maxChanges` of each page asked for. */
    val asked = mutableListOf<Int>()

    /** The answer to a request [body] that is one `Email/changes`, or null for any other. */
    fun answer(body: String): String? {
        val arguments = callsIn(body).singleOrNull { it.name == "Email/changes" }?.arguments ?: return null
        val most = arguments.getValue("maxChanges").jsonPrimitive.int
        asked += most
        if (most > refusesOver) return """{"methodResponses": [["error", {"type": "$refusal"}, "c0"]]}"""
        val from =
            arguments
                .getValue("sinceState")
                .jsonPrimitive.content
                .drop(1)
                .toInt()
        val to = minOf(size, from + minOf(most, cap))
        return """{"methodResponses": [["Email/changes", {"oldState": "s$from", "newState": "s$to",
            "hasMoreChanges": ${to < size}, "created": [${(from + 1..to).joinToString { "\"m$it\"" }}]}, "c0"]]}"""
    }
}
