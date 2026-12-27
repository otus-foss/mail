package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.data.JmapEmailWriter
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.callsIn
import com.otusfoss.mail.testing.emailWriter
import com.otusfoss.mail.testing.mailMessage
import com.otusfoss.mail.testing.mailboxRoles
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MessageDeletionStateTest {
    private val sets = mutableListOf<JsonObject>()
    private var queried = false
    private val message =
        mailMessage(
            "ada/m1",
            subject = "Keep the archived copy",
            received = ReceivedAt("2026-10-24", "09:30"),
            location =
                MailLocation(
                    "Trash",
                    "Ada",
                    "ada",
                    mailboxId = "trash",
                    mailboxIds = setOf("trash"),
                    mailboxRole = MailboxRole.Trash,
                ),
            emailId = "m1",
        )

    @Test
    fun aCopyArchivedSinceTheInboxLoadedIsRemovedOnlyFromTrash() =
        runTest {
            val removed = cleaner("""{"trash":true,"archive":true}""").delete(listOf(message))
            assertEquals(setOf(message.id), removed)
            val patch =
                sets
                    .single()
                    .getValue("update")
                    .jsonObject
                    .getValue("m1")
                    .jsonObject
            assertEquals(setOf("mailboxIds/trash"), patch.keys)
            assertFalse("destroy" in sets.single())
            assertEquals("fresh", ifInState())
        }

    @Test
    fun concurrentMembershipChangesRejectTheDestroyWithoutRetryingTheStalePlan() =
        runTest {
            val removed = cleaner("""{"trash":true}""", stateMismatch = true).delete(listOf(message))
            assertTrue(removed.isEmpty())
            assertEquals(1, sets.size)
            assertEquals("fresh", ifInState())
            assertEquals(
                listOf("m1"),
                sets
                    .single()
                    .getValue("destroy")
                    .jsonArray
                    .map { it.jsonPrimitive.content },
            )
        }

    @Test
    fun anEmailAlreadyMovedOutOfTrashIsNotDestroyedInItsNewFolder() =
        runTest {
            val removed = cleaner("""{"archive":true}""").delete(listOf(message))
            assertEquals(setOf(message.id), removed)
            assertTrue(sets.isEmpty())
        }

    @Test
    fun emptyFolderAlsoRechecksMembershipAfterEnumeratingTheFolder() =
        runTest {
            val removed = cleaner("""{"trash":true,"archive":true}""").empty("ada", "trash")
            assertTrue(removed.complete)
            assertEquals(setOf("m1"), removed.emailIds)
            assertFalse("destroy" in sets.single())
            assertEquals("fresh", ifInState())
        }

    private fun cleaner(
        mailboxes: String,
        stateMismatch: Boolean = false,
    ): JmapEmailWriter =
        emailWriter(
            adaConnections { body ->
                val (method, arguments) = callsIn(body).first()
                when (method) {
                    "Mailbox/get" -> mailboxRoles("trash" to "trash")
                    "Email/query" -> queryReply()
                    "Email/get" -> membershipReply(mailboxes)
                    "Email/set" -> setReply(arguments, stateMismatch)
                    else -> error("Unexpected call")
                }
            },
        )

    private fun membershipReply(mailboxes: String) =
        """{"methodResponses":[["Email/get",
                    {"state":"fresh","list":[{"id":"m1","mailboxIds":$mailboxes}]},"c0"]]}"""

    private fun setReply(
        arguments: JsonObject,
        stateMismatch: Boolean,
    ): String {
        sets += arguments
        if (stateMismatch) return """{"methodResponses":[["error",{"type":"stateMismatch"},"c0"]]}"""
        val result = if ("destroy" in arguments) """"destroyed":["m1"]""" else """"updated":{"m1":null}"""
        return """{"methodResponses":[["Email/set",{"newState":"next",$result},"c0"]]}"""
    }

    private fun ifInState() =
        sets
            .single()
            .getValue("ifInState")
            .jsonPrimitive.content

    private fun queryReply(): String {
        val ids = if (queried) "" else """"m1""""
        val emails = if (queried) "" else """{"id":"m1","mailboxIds":{"trash":true}}"""
        val position = if (queried) 1 else 0
        queried = true
        return """{"methodResponses":[
            ["Email/query",{"ids":[$ids],"position":$position},"c0"],
            ["Email/get",{"state":"old","list":[$emails]},"c1"]]}"""
    }
}
