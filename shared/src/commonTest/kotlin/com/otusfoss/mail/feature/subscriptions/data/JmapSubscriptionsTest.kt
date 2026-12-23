package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.SUBMISSION_SESSION
import com.otusfoss.mail.testing.adaConnections
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.answerEach
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlinx.io.IOException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

class JmapSubscriptionsTest {
    private val server = NewsletterServer()
    private val cache = InMemoryMailCache()
    private val clock =
        object : Clock {
            override fun now() = Instant.parse("2026-12-22T00:00:00Z")
        }

    private val domains = AvatarDomainResolver { host -> host.split('.').takeLast(2).joinToString(".") }

    private fun source(connections: JmapConnections = server.connections()) =
        JmapSubscriptions(
            connections,
            cache,
            Mailboxes(cache),
            ServerSites(domains),
            domains,
            clock,
        ) { TimeZone.UTC }

    private fun addShopAndClub() {
        server.emails +=
            listOf(
                mail("plain", "2026-12-21", from = "bo@example.org", leave = null),
                mail("s1", "2026-12-02"),
                mail("s2", "2026-12-20"),
                mail("c1", "2026-12-10", from = "weekly@club.example.org", name = ""),
                mail("binned", "2026-12-19", from = "spam@example.org", box = "t"),
                mail("ancient", "2024-01-01", from = "old@example.org"),
            )
    }

    @Test
    fun theScanFindsNewslettersNewestFirstOutsideTrashAndTheLastYear() =
        runTest {
            addShopAndClub()
            val load = source().load().toList().last()
            assertEquals(listOf("Shop", "weekly@club.example.org"), load.found.map { it.name })
            assertEquals(emptySet(), load.failedAccounts)
        }

    @Test
    fun aServerThatIgnoresHeaderConditionsIsReadWithoutThem() =
        runTest {
            server.ignoresHeaders = true
            addShopAndClub()
            val load = source().load().toList().last()
            assertEquals(listOf("Shop", "weekly@club.example.org"), load.found.map { it.name })
            assertEquals(listOf(true, false), server.queries.map { "header" in it.toString() })
        }

    @Test
    fun offlineAfterARestartTheDevicesRowsStay() =
        runTest {
            addShopAndClub()
            source().load().toList()
            server.down = true
            val restarted = source()
            assertEquals(listOf("Shop", "weekly@club.example.org"), restarted.cached().map { it.name })
            val load = restarted.load().toList().last()
            assertEquals(setOf("ada"), load.failedAccounts)
            assertEquals(2, load.found.size)
        }

    @Test
    fun manyNewslettersLoadInPagesThatOnlyAddRows() =
        runTest {
            server.emails +=
                (0 until 250).map {
                    mail("m$it", "2026-11-${(1 + it % 28).toString().padStart(2, '0')}", from = "n$it@example.org")
                }
            val loads = source().load().toList()
            assertTrue(loads.size > 1)
            assertEquals(250, loads.last().found.size)
            loads.zipWithNext().forEach { (shown, next) ->
                assertEquals(shown.found.map { it.key }, next.found.take(shown.found.size).map { it.key })
            }
        }

    @Test
    fun eachAccountKeepsItsOwnRowForTheSameNewsletter() =
        runTest {
            server.emails += mail("s1", "2026-12-02")
            // The test server knows one password, so the second account signs in with Ada's.
            val other = ADA_LOGIN.copy(id = "other", name = "Other")
            val found =
                source(server.connections(other))
                    .load()
                    .toList()
                    .last()
                    .found
            assertEquals(setOf("ada", "other"), found.map { it.key.accountId }.toSet())
        }

    @Test
    fun rereadingAMailGetsTheOneClickHeaderAListRowDoesNotHold() =
        runTest {
            server.emails += mail("s1", "2026-12-02", post = true)
            cache.write("ada") { put(CacheKind.Email, "s1", mail("s1", "2026-12-02", post = false)) }
            val source = source()
            val row = source.cached().single().leavable!!
            assertEquals(false, row.unsubscribe?.oneClick)
            assertEquals(true, source.reread(row)?.unsubscribe?.oneClick)
        }

    @Test
    fun aListMailWouldNeverWriteToOffersNoUnsubscribe() =
        runTest {
            server.emails +=
                listOf(
                    mail("s1", "2026-12-20", from = "a@sure.example", leave = "mailto:x@sure.example", verified = true),
                    mail("s2", "2026-12-19", from = "b@forged.example", leave = "mailto:x@forged.example"),
                    mail(
                        "s3",
                        "2026-12-18",
                        from = "c@mine.example.org",
                        leave = "mailto:x@example.org",
                        verified = true,
                    ),
                )
            val found =
                source()
                    .load()
                    .toList()
                    .last()
                    .found
            assertEquals(listOf(true, false, false), found.map { it.leavable != null })
        }

    private fun mail(
        id: String,
        day: String,
        from: String = "news@shop.example.org",
        name: String = "Shop",
        leave: String? = "https://shop.example.org/u",
        post: Boolean = false,
        box: String = "a",
        verified: Boolean = false,
    ): String {
        val unsubscribe = leave?.let { """, "header:List-Unsubscribe:asURLs": ["$it"]""" }.orEmpty()
        val oneClick =
            if (post) """, "header:List-Unsubscribe-Post:asText": "List-Unsubscribe=One-Click"""" else ""
        val pass = "mail.example.org; dmarc=pass header.from=${from.substringAfter('@')}"
        val results = if (verified) """, "header:Authentication-Results:asRaw:all": ["$pass"]""" else ""
        return """{"id": "$id", "receivedAt": "${day}T08:00:00Z", "mailboxIds": {"$box": true},
            "from": [{"name": "$name", "email": "$from"}]$unsubscribe$oneClick$results}"""
    }
}

/** A mail server whose `Email/query` knows the conditions the newsletter scan sends. */
private class NewsletterServer {
    val emails = mutableListOf<String>()
    val queries = mutableListOf<JsonObject>()
    var ignoresHeaders = false
    var down = false

    fun connections(vararg others: JmapLogin): JmapConnections =
        adaConnections(SUBMISSION_SESSION, adaLogins(*others)) { body ->
            if (down) throw IOException("The network is down")
            var found = emptyList<JsonObject>()
            answerEach(body) { method, arguments, _ ->
                when (method) {
                    "Email/query" -> {
                        queries += arguments
                        val matching = matching(arguments.getValue("filter").jsonObject)
                        val position = arguments["position"]?.jsonPrimitive?.int ?: 0
                        found = matching.drop(position).take(arguments.getValue("limit").jsonPrimitive.int)
                        val ids = JsonArray(found.map { it.getValue("id") })
                        """{"accountId": "d333333", "ids": $ids, "position": $position}"""
                    }

                    "Email/get" -> {
                        val asked = arguments["ids"]?.jsonArray?.map { it.jsonPrimitive.content }
                        val list = asked?.let { ids -> all().filter { it.id in ids } } ?: found
                        """{"accountId": "d333333", "state": "e", "list": ${JsonArray(list)}, "notFound": []}"""
                    }

                    "Mailbox/get" -> {
                        MAILBOXES
                    }

                    else -> {
                        error("unexpected $method")
                    }
                }
            }
        }

    private fun all(): List<JsonObject> = emails.map { Json.parseToJsonElement(it).jsonObject }

    /** Every condition is under one AND; header conditions come as their own OR. */
    private fun matching(filter: JsonObject): List<JsonObject> {
        val conditions = filter["conditions"]?.jsonArray?.map { it.jsonObject } ?: listOf(filter)
        val after = conditions.firstNotNullOf { it["after"] }.jsonPrimitive.content
        val bins = conditions.firstNotNullOfOrNull { it["inMailboxOtherThan"] }?.jsonArray.orEmpty()
        val byHeader = "header" in filter.toString()
        if (byHeader && ignoresHeaders) return emptyList()
        return all()
            .filter { it.text("receivedAt") >= after }
            .filter { email ->
                email
                    .getValue("mailboxIds")
                    .jsonObject.keys
                    .any { box -> bins.none { it.text == box } }
            }.filter { !byHeader || LIST_HEADER in it }
            .sortedByDescending { it.text("receivedAt") }
    }

    private val JsonObject.id: String get() = text("id")
    private val JsonElement.text: String get() = jsonPrimitive.content

    private fun JsonObject.text(name: String): String = getValue(name).jsonPrimitive.content

    private companion object {
        const val LIST_HEADER = "header:List-Unsubscribe:asURLs"
        const val MAILBOXES = """{"accountId": "d333333", "state": "m", "notFound": [], "list": [
            {"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "t", "name": "Trash", "role": "trash"}]}"""
    }
}
