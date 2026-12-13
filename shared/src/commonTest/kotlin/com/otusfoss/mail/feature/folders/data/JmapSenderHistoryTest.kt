package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.testing.CONTACTS_ONLY_SESSION
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JmapSenderHistoryTest {
    private val message =
        mailMessage("ada/m1", MailSender("Billing", "billing@acme.example"), subject = "Invoice", emailId = "m1")

    private fun history(
        session: String = STALWART_SESSION,
        reply: suspend (String) -> String,
    ): JmapSenderHistory = JmapSenderHistory(adaConnections(session, api = reply))

    @Test
    fun theSendersNewestMailIsQueriedAndOnlyItsFoldersAreRead() =
        runTest {
            val sent = mutableListOf<String>()
            val folders =
                history {
                    sent += it
                    """{"methodResponses": [["Email/query", {"ids": ["m1", "m2"]}, "c0"],
                    ["Email/get", {"state": "e", "list": [{"id": "m1", "mailboxIds": {"a": true}},
                    {"id": "m2", "mailboxIds": {"r": true, "x": false}}]}, "c1"]]}"""
                }.recentFolders(message)
            assertEquals(listOf(setOf("a"), setOf("r")), folders)
            val request = sent.single()
            assertTrue("\"filter\":{\"from\":\"billing@acme.example\"}" in request, request)
            assertTrue("\"limit\":50" in request, request)
            assertTrue("\"properties\":[\"id\",\"mailboxIds\"]" in request, request)
        }

    @Test
    fun aFailedQueryOrASuppliedMessageGivesNoHistory() =
        runTest {
            val failing = history { error("The server is down") }
            assertEquals(emptyList(), history { "not json" }.recentFolders(message))
            assertEquals(emptyList(), failing.recentFolders(message.copy(emailId = "")))
        }

    @Test
    fun aLoginWithoutMailHasNoHistory() =
        runTest {
            val contactsOnly = history(CONTACTS_ONLY_SESSION) { error("Nothing is sent") }
            assertEquals(emptyList(), contactsOnly.recentFolders(message))
        }
}
