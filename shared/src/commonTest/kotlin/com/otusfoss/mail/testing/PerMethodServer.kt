package com.otusfoss.mail.testing

import com.otusfoss.core.jmap.JmapConnections
import kotlinx.serialization.json.JsonObject

/**
 * Connections to a [stalwartLike] server, signed in as [ADA_LOGIN], that answers each method call
 * with the arguments [answer] gives for it and records the call in [calls]. An [answer] that throws
 * loses the answer to the whole request, as a dropped connection does.
 */
internal fun perMethodServer(
    calls: MutableList<Pair<String, JsonObject>>,
    answer: (method: String, arguments: JsonObject) -> String,
): JmapConnections =
    adaConnections(SUBMISSION_SESSION) { body ->
        answerEach(body) { method, arguments, _ ->
            calls += method to arguments
            answer(method, arguments)
        }
    }
