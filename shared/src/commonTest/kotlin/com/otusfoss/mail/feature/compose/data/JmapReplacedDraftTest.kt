package com.otusfoss.mail.feature.compose.data

import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.composeMail
import com.otusfoss.mail.testing.perMethodServer
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** Whether a save deletes the copy it replaces, which another client may have sent meanwhile. */
class JmapReplacedDraftTest {
    private val calls = mutableListOf<Pair<String, JsonObject>>()

    @Test
    fun aCopyAnotherClientSentStaysWhenTheDraftIsSavedAgain() =
        runTest {
            save(keywords = "{}", status = "final")
            assertEquals(0, destroyed())
        }

    @Test
    fun aCopyWhoseSendWasCanceledGoesThoughItIsNoDraftAgain() =
        runTest {
            save(keywords = "{}", status = "canceled")
            assertEquals(1, destroyed())
        }

    private fun destroyed() = calls.count { (method, arguments) -> method == "Email/set" && "destroy" in arguments }

    /** Saves the draft whose copy `old` has [keywords] and one submission with [status]. */
    private suspend fun save(
        keywords: String,
        status: String,
    ) {
        val connections =
            perMethodServer(calls) { method, arguments ->
                when (method) {
                    "Mailbox/get" -> {
                        """{"state": "m", "list": [{"id": "dr", "role": "drafts"}]}"""
                    }

                    "EmailSubmission/query" -> {
                        """{"queryState": "q", "ids": ["s"], "position": 0}"""
                    }

                    "EmailSubmission/get" -> {
                        """{"state": "s", "list": [{"id": "s", "undoStatus": "$status"}], "notFound": []}"""
                    }

                    "Email/get" -> {
                        val copy = """{"id": "old", "keywords": $keywords, "receivedAt": "2026-11-10T12:00:00Z"}"""
                        """{"state": "e", "list": [$copy], "notFound": []}"""
                    }

                    else -> {
                        if ("create" in arguments) {
                            """{"newState": "n", "created": {"draft": {"id": "e9"}}}"""
                        } else {
                            """{"newState": "n", "destroyed": ["old"]}"""
                        }
                    }
                }
            }
        composeMail(connections).drafts.save(Draft(ADA_LOGIN.id, emailId = "old", body = "Hi")).getOrThrow()
    }
}
