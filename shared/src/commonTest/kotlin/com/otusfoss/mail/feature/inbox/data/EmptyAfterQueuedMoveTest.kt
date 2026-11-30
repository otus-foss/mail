package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.Deletion
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.emailWriter
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Deleting for good waits for the moves and marks the user made offline. */
class EmptyAfterQueuedMoveTest {
    private val destroys = mutableListOf<String>()

    /** A server that still lists m1 in Trash and answers everything but the move, which keeps dropping. */
    private fun answer(body: String): String =
        when {
            "mailboxIds/in" in body -> throw IOException("the move drops")
            "Email/query" in body -> QUERY_REPLY
            "Email/get" in body -> GET_REPLY
            else -> destroy(body)
        }

    private fun destroy(body: String): String {
        destroys += body
        return SET_REPLY
    }

    private val restored =
        mailMessage(
            "ada/m1",
            subject = "Order",
            location = MailLocation("Trash", "Ada", "ada", mailboxId = "t", mailboxIds = setOf("t")),
            emailId = "m1",
        )

    @Test
    fun emptyingTrashWhileAMoveOutOfItWaitsDestroysNothing() =
        runTest {
            val writer = emailWriter(adaConnections(api = ::answer))
            assertTrue(writer.move(restored, "in", leaving = setOf("t")), "the move waits and shows")
            val emptied = writer.empty("ada", "t")
            assertEquals(Deletion(emptySet(), complete = false), emptied)
            assertFalse(destroys.any { "destroy" in it }, "nothing was destroyed: $destroys")
        }

    private companion object {
        const val QUERY_REPLY =
            """{"methodResponses": [["Email/query", {"ids": ["m1"], "position": 0}, "c0"],
            ["Email/get", {"state": "e", "list": [{"id": "m1", "mailboxIds": {"t": true}}]}, "c1"]]}"""
        const val GET_REPLY =
            """{"methodResponses": [
            ["Email/get", {"state": "e", "list": [{"id": "m1", "mailboxIds": {"t": true}}]}, "c0"]]}"""
        const val SET_REPLY =
            """{"methodResponses": [["Email/set", {"newState": "e2", "destroyed": ["m1"]}, "c0"]]}"""
    }
}
