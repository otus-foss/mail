package com.otusfoss.mail.feature.contacts.data

import com.otusfoss.core.jscontact.Card
import com.otusfoss.core.jscontact.Name
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.feature.contacts.domain.BookKey
import com.otusfoss.mail.feature.contacts.domain.CardKey
import com.otusfoss.mail.feature.contacts.domain.ContactAnswer
import com.otusfoss.mail.feature.contacts.domain.ContactWriteException
import com.otusfoss.mail.feature.contacts.domain.ContactWriteFailure
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.CONTACTS_ONLY_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** What a group of contact changes looks like on the wire, and how its answer reads. */
class ContactRequestsTest {
    private val book = BookKey(ADA_LOGIN.id, "c1", "b1")
    private val requests = mutableListOf<String>()

    @Test
    fun eachCardOfARequestGetsItsOwnAnswer() =
        runTest {
            val repository =
                repository {
                    set(
                        """"created": {"new0": {"id": "s1"}},
                        "notCreated": {"new1": {"type": "forbidden"}, "new2": {"type": "invalidProperties"}}""",
                    )
                }
            assertEquals(
                listOf(
                    ContactAnswer(key("s1")),
                    ContactAnswer(refusal = ContactWriteFailure.ReadOnly),
                    ContactAnswer(refusal = ContactWriteFailure.Refused),
                ),
                repository.create(book, cards(3)),
            )
            assertEquals(1, requests.size)
        }

    @Test
    fun aCardThatIsGoneAlreadyCountsAsDeleted() =
        runTest {
            val repository =
                repository {
                    set(
                        """"destroyed": ["s1"],
                        "notDestroyed": {"s2": {"type": "notFound"}, "s3": {"type": "forbidden"}}""",
                    )
                }
            assertEquals(
                listOf(ContactAnswer(), ContactAnswer(), ContactAnswer(refusal = ContactWriteFailure.ReadOnly)),
                repository.delete(listOf("s1", "s2", "s3").map(::key)),
            )
        }

    @Test
    fun aRequestHoldsNoMoreCardsThanTheServerTakes() =
        runTest {
            val repository = repository(limits = """"maxObjectsInSet": 2""") { allCreated(it) }
            assertEquals(2, repository.create(book, cards(5)).size)
            assertEquals(2, created(requests.single()).size)
        }

    @Test
    fun aRequestHoldsNoMoreBytesThanTheServerTakes() =
        runTest {
            val limit = 4_000
            val repository = repository(limits = """"maxSizeRequest": $limit""") { allCreated(it) }
            // Each é is two bytes.
            val large = List(6) { card(it).copy(prodId = "é".repeat(500)) }
            val sent = repository.create(book, large).size
            assertTrue(sent in 2..3, "$sent cards of about 1.1 kB")
            assertTrue(requests.single().encodeToByteArray().size <= limit)
        }

    @Test
    fun cardsWithPhotosAreSpreadOverRequestsASlowConnectionCanFinish() =
        runTest {
            val repository = repository { allCreated(it) }
            val photos = List(5) { card(it).copy(prodId = "x".repeat(90_000)) }
            assertEquals(2, repository.create(book, photos).size)
            val huge = card(0).copy(prodId = "x".repeat(500_000))
            assertEquals(
                1,
                repository.create(book, listOf(huge) + cards(2)).size,
                "It goes alone, for the server to judge",
            )
        }

    @Test
    fun severalCardsAreLookedUpInOneRequest() =
        runTest {
            val repository = repository { found(listOf("s2" to "u2", "s3" to "u2", "s0" to "u0", "s9" to "u0")) }
            val cards = cards(3) + card(2)
            assertEquals(
                listOf(key("s9"), null, key("s2"), key("s3")),
                repository.findCreated(book, cards, ignore = setOf(key("s0"))),
                "Two cards with one uid each get a card of their own",
            )
            val filter =
                calls(requests.single())
                    .first()
                    .jsonArray[1]
                    .jsonObject
                    .getValue("filter")
                    .jsonObject
            assertEquals("OR", filter.getValue("operator").jsonPrimitive.content)
            assertEquals(3, filter.getValue("conditions").jsonArray.size)
        }

    @Test
    fun aLookupThatMayLeaveCardsOutIsNoAnswer() =
        runTest {
            val cutShort = repository { found(listOf("s0" to "u0", "s1" to "u1"), limit = 2) }
            assertNull(cutShort.findCreated(book, cards(3), emptySet()))
            val withoutUids = repository { found(listOf("s0" to null)) }
            assertNull(withoutUids.findCreated(book, cards(3), emptySet()))
            assertEquals(listOf(key("s0")), withoutUids.findCreated(book, cards(1), emptySet()))
        }

    @Test
    fun aServerWithoutTheUidFilterIsAskedForOneCardAndThenGetsItAgain() =
        runTest {
            val repository = repository { error("unsupportedFilter") }
            assertNull(repository.findCreated(book, cards(2), emptySet()))
            assertEquals(listOf(null), repository.findCreated(book, cards(1), emptySet()))
        }

    @Test
    fun aLookupTheServerFailsIsNotTakenForAMissingCard() =
        runTest {
            val repository = repository { error("serverFail") }
            val failure = assertFailsWith<ContactWriteException> { repository.findCreated(book, cards(1), emptySet()) }
            assertEquals(ContactWriteFailure.Failing, failure.failure)
        }

    private fun repository(
        limits: String = "",
        answer: (String) -> String,
    ): JmapContactRepository {
        requests.clear()
        val core = "\"urn:ietf:params:jmap:core\": {"
        val session = CONTACTS_ONLY_SESSION.replace(core, core + limits)
        val connections =
            adaConnections(session) { request ->
                requests += request
                answer(request)
            }
        return JmapContactRepository(connections, InMemoryMailCache())
    }

    private fun key(id: String) = CardKey(book.loginId, book.accountId, id)

    private fun cards(count: Int) = List(count, ::card)

    private fun card(number: Int) = Card(name = Name(full = "Card $number"), uid = "u$number")

    private fun calls(request: String): JsonArray =
        Json
            .parseToJsonElement(request)
            .jsonObject
            .getValue("methodCalls")
            .jsonArray

    private fun created(request: String): JsonObject =
        calls(request)
            .single()
            .jsonArray[1]
            .jsonObject
            .getValue("create")
            .jsonObject

    /** The answer of a server that saves every card of [request]. */
    private fun allCreated(request: String) =
        set(""""created": {${created(request).keys.joinToString { """"$it": {"id": "s-$it"}""" }}}""")

    private fun set(outcomes: String) =
        """{"methodResponses": [["ContactCard/set", {"accountId": "c1", "newState": "2", $outcomes}, "c0"]]}"""

    private fun error(type: String) =
        """{"methodResponses": [["error", {"type": "$type"}, "c0"],
            ["error", {"type": "invalidResultReference"}, "c1"]]}"""

    private fun found(
        cards: List<Pair<String, String?>>,
        limit: Int? = null,
    ): String {
        val ids = cards.joinToString { (id, _) -> "\"$id\"" }
        val list = cards.joinToString { (id, uid) -> """{"id": "$id"${uid?.let { """, "uid": "$it"""" }.orEmpty()}}""" }
        return """{"methodResponses": [
            ["ContactCard/query", {"accountId": "c1", "queryState": "1", "ids": [$ids]
                ${limit?.let { ", \"limit\": $it" }.orEmpty()}}, "c0"],
            ["ContactCard/get", {"accountId": "c1", "state": "1", "list": [$list], "notFound": []}, "c1"]]}"""
    }
}
