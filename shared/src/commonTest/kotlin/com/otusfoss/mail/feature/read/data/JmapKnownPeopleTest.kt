package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class JmapKnownPeopleTest {
    private val requests = mutableListOf<String>()

    /** Contacts and sent mail are asked for at the same time, on the server's threads. */
    private val recording = Mutex()

    /** The mail account also holds address books. */
    private val contactsSession =
        STALWART_SESSION
            .replace(
                "\"urn:ietf:params:jmap:mail\": {}},",
                "\"urn:ietf:params:jmap:mail\": {}, \"urn:ietf:params:jmap:contacts\": {}},",
            ).replace(
                "\"urn:ietf:params:jmap:mail\": {}}}}",
                "\"urn:ietf:params:jmap:mail\": {}, \"urn:ietf:params:jmap:contacts\": {}}}}",
            ).replace(
                "\"primaryAccounts\": {\"urn:ietf:params:jmap:mail\": \"d333333\"}",
                "\"primaryAccounts\": {\"urn:ietf:params:jmap:mail\": \"d333333\", " +
                    "\"urn:ietf:params:jmap:contacts\": \"d333333\"}",
            )

    /** Makes every contacts request fail. */
    private var contactsFail = false

    private var sentMark = ""

    private fun people(session: String = contactsSession): JmapKnownPeople {
        val connections =
            adaConnections(session) { body ->
                recording.withLock { requests += body }
                when {
                    "ContactCard/query" in body && contactsFail -> FAILED
                    "ContactCard/query" in body -> CARDS
                    "Mailbox/get" in body -> SENT_FOLDER
                    "Email/query" in body -> SENT_QUERY
                    else -> sentMail(body)
                }
            }
        return JmapKnownPeople(connections, Mailboxes(InMemoryMailCache()))
    }

    @Test
    fun contactsAndEveryoneTheUserWroteToAreKnownInLowercase() =
        runTest {
            val known = people().addresses("ada")
            val expected = setOf("grace@example.org", "radia@example.org", "bo@example.org", "kay@example.org")
            assertEquals(expected + "ken@example.org", known.map { it.value }.toSet())
            assertTrue(requests.any { "\"inMailbox\":\"s\"" in it && "\"limit\":500" in it }, requests.toString())
        }

    @Test
    fun sentMailIsReadInBatchesTheServerAllows() =
        runTest {
            val small = STALWART_SESSION.replace("$CORE: {}", "$CORE: {\"maxObjectsInGet\": 1}")
            val known = setOf("radia@example.org", "bo@example.org", "kay@example.org", "ken@example.org")
            assertEquals(known, people(small).addresses("ada").map { it.value }.toSet())
            assertEquals(2, requests.count { "Email/get" in it }, requests.toString())
        }

    @Test
    fun theAddressOfAListTheUserLeftIsNotOneTheyWroteTo() =
        runTest {
            sentMark = """"keywords": {"otus-unsubscribe": true}, """
            val known = setOf("radia@example.org", "bo@example.org", "kay@example.org")
            assertEquals(known, people(STALWART_SESSION).addresses("ada").map { it.value }.toSet())
            assertTrue(requests.any { "\"keywords\"" in it }, requests.toString())
        }

    @Test
    fun theSetIsKeptForLaterOpens() =
        runTest {
            val people = people(STALWART_SESSION)
            people.addresses("ada")
            val asked = requests.size
            val known = setOf("radia@example.org", "bo@example.org", "kay@example.org", "ken@example.org")
            assertEquals(known, people.addresses("ada").map { it.value }.toSet())
            assertEquals(asked, requests.size, "The second open asks nothing")
        }

    @Test
    fun aFailedContactsRequestKnowsNobodyAndIsNotKept() =
        runTest {
            val people = people()
            contactsFail = true
            assertEquals(null, people.loaded("ada"))
            assertEquals(emptySet(), people.addresses("ada"))
            contactsFail = false
            assertEquals(5, people.loaded("ada")?.size)
        }

    /** The sent emails an `Email/get` [body] names, in one response. */
    private fun sentMail(body: String): String {
        val marked = M2.replace("\"to\"", "$sentMark\"to\"")
        val list = listOfNotNull(M1.takeIf { "\"m1\"" in body }, marked.takeIf { "\"m2\"" in body })
        return """{"methodResponses": [["Email/get", {"state": "e", "list": [${list.joinToString()}]}, "c0"]]}"""
    }

    private companion object {
        const val CORE = "\"urn:ietf:params:jmap:core\""
        const val FAILED = """{"methodResponses": [["error", {"type": "serverFail"}, "c0"]]}"""
        const val CARDS = """{"methodResponses": [
            ["ContactCard/query", {"queryState": "q", "ids": ["c1"]}, "c0"],
            ["ContactCard/get", {"state": "c", "list": [
              {"id": "c1", "name": {"full": "Grace"}, "emails": {"e": {"address": "Grace@Example.org"}}}]}, "c1"]]}"""
        const val SENT_FOLDER = """{"methodResponses": [["Mailbox/get", {"state": "m", "list": [
            {"id": "s", "role": "sent"}]}, "c0"]]}"""
        const val SENT_QUERY =
            """{"methodResponses": [["Email/query", {"queryState": "q", "ids": ["m1", "m2"]}, "c0"]]}"""
        const val M1 = """{"id": "m1", "receivedAt": "2026-10-04T09:00:00Z",
              "to": [{"email": "Radia@example.org"}], "cc": [{"email": "bo@example.org"}],
              "bcc": [{"email": "kay@example.org"}]}"""
        const val M2 = """{"id": "m2", "receivedAt": "2026-10-03T09:00:00Z", "to": [{"email": "ken@example.org"}]}"""
    }
}
