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
    private val calls = mutableListOf<String>()
    private var offline = true

    private val writer =
        emailWriter(
            adaConnections { body ->
                if (offline) throw IOException("offline")
                calls += body
                error("unexpected call while the test is offline: $body")
            },
        )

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
            assertTrue(writer.move(restored, "in", leaving = setOf("t")), "the move waits and shows")
            val emptied = writer.empty("ada", "t")
            assertEquals(Deletion(emptySet(), complete = false), emptied)
            assertFalse(calls.any { "destroy" in it }, "nothing was destroyed: $calls")
        }
}
