package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.TrimCutoffs
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.withContent
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class JmapMessageBodiesTest {
    private val requests = mutableListOf<String>()

    private fun bodies(
        email: String,
        cache: MailCache = InMemoryMailCache(),
        files: Map<String, ByteArray> = emptyMap(),
        parsing: CoroutineContext = Dispatchers.Default,
        trackForwards: Boolean = false,
    ): JmapMessageBodies {
        val connections =
            adaConnections(DOWNLOAD_SESSION, files = files) { body ->
                requests += body
                """{"methodResponses": [["Email/get", {"state": "e", "list": [$email]}, "c0"]]}"""
            }
        return JmapMessageBodies(connections, cache, parsing = parsing, trackForwards = trackForwards)
    }

    private val opened = OPENED_MESSAGE

    @Test
    fun anAnswerForAnotherMessageIsNotTheBody() =
        runTest {
            val other = """{"id":"e2","attachments":[],"textBody":[{"partId":"1","type":"text/plain"}],
            "bodyValues":{"1":{"value":"Other conversation"}}}"""

            assertNull(bodies(other).content(opened).single())
        }

    @Test
    fun theListingAndLoadedBodyUseTheSameServerVerdict() =
        runTest {
            val listed =
                EmailObject(
                    id = "e1",
                    receivedAt = "2026-10-04T09:30:00Z",
                    subject = "Eine Sendung ist unterwegs für Sie",
                    from = listOf(EmailAddress(email = "paket@planzer-paket.ch")),
                    authenticationResults = listOf("mx.example.org; dmarc=pass header.from=planzer-paket.ch"),
                    preview = "Sendungsnummer: 0815471108154711. Ihr Planzer-Team",
                )
            val email = """{"id":"e1","receivedAt":"2026-10-04T09:30:00Z","attachments":[],
            "textBody":[{"partId":"1","type":"text/plain"}],
            "bodyValues":{"1":{"value":"Sendungsnummer: 0815471108154711"}}}"""
            val reader = bodies(email)
            val trusted = listed.toMessage(opened.location, TimeZone.UTC, "example.org")
            val shipment = assertNotNull(reader.content(trusted).single()?.shipment)
            assertEquals("Planzer Paket", shipment.carrier)
            assertEquals(DeliveryStage.InTransit, shipment.stage)
            assertEquals(trusted.previewShipment()?.url, shipment.url)
            val spam = trusted.copy(location = trusted.location.copy(mailboxIds = setOf("in", "spam")))
            assertNull(spam.previewShipment(setOf("spam")))
            val other = listed.toMessage(opened.location, TimeZone.UTC, "another.example")
            assertNull(other.previewShipment())
            val body = assertNotNull(reader.content(other).single())
            assertNull(body.shipment)
            assertTrue(body.text.contains("0815471108154711"))
        }

    @Test
    fun aForwardedPlanzerNoticeNeedsTheVerifiedOuterSenderInBothViews() =
        runTest {
            val listed =
                EmailObject(
                    id = "e1",
                    receivedAt = "2026-10-04T09:30:00Z",
                    subject = "WG: Paket",
                    from = listOf(EmailAddress(email = "mail@galaxus.ch")),
                    authenticationResults = listOf("mx.example.org; dmarc=pass header.from=galaxus.ch"),
                    preview = "Sendungsnummer: 12345.0012345678. Empfängerportal",
                )
            val header = "<p>From: Planzer Paket</p><p>Subject: Paket</p><p>To: Alex</p>"
            val note = "Weitergeleitete Nachricht. ".repeat(12)
            val email =
                """{"id":"e1","receivedAt":"2026-10-04T09:30:00Z","attachments":[],
                "htmlBody":[{"partId":"1","type":"text/html"}],
                "bodyValues":{"1":{"value":"$note$header<h2>Ihre Sendung ist unterwegs zu Ihnen</h2><p>Grüezi</p>""" +
                    """<p>Zustelltag: Donnerstag, 10. Dezember</p><p>Zustelladresse: Beispielweg 1, Zürich</p>""" +
                    """<p>Zustellmethode: Ohne Unterschrift</p><b>Sendungsnummer:</b><p>12345.0012345678</p>"}}}"""
            val message = listed.toMessage(opened.location, TimeZone.UTC, "example.org")
            assertNull(message.previewShipment())
            assertNull(bodies(email).content(message).single()?.shipment)
            val dev = bodies(email, trackForwards = true)
            val shipment = assertNotNull(dev.content(message).single()?.shipment)
            assertEquals("12345.0012345678", shipment.number)
            assertEquals(DeliveryStage.InTransit, shipment.stage)
            assertEquals(shipment.url, message.previewShipment(trackForwards = true)?.url)
            val other = listed.toMessage(opened.location, TimeZone.UTC, "another.example")
            assertNull(other.previewShipment(trackForwards = true))
            assertNull(dev.content(other).single()?.shipment)
        }

    @Test
    fun aPlainMessageLoadsItsWholeTextAndNoHtml() =
        runTest {
            val content =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z",
                        "textBody": [{"partId": "1", "type": "text/plain"}],
                        "htmlBody": [{"partId": "1", "type": "text/plain"}],
                        "bodyValues": {"1": {"value": "Line one\nLine two, after the preview"}}}""",
                ).content(opened).last()
            assertNotNull(content)
            val text = "Line one\nLine two, after the preview"
            assertEquals(text, content.text)
            assertNull(content.html)
            assertEquals(text, opened.withContent(content).body, "Replies quote all of it")
            val request = requests.single()
            assertTrue("\"fetchTextBodyValues\":true" in request, request)
            assertTrue("\"textBody\"" in request && "\"htmlBody\"" in request, request)
        }

    @Test
    fun anHtmlMessageLoadsBothItsHtmlAndItsTextAndACutIsMarked() =
        runTest {
            val content =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z",
                        "textBody": [{"partId": "1", "type": "text/html"}],
                        "htmlBody": [{"partId": "1", "type": "text/html"}],
                        "bodyValues": {"1": {"value": "<p>Hello &amp; welcome</p>", "isTruncated": true}}}""",
                ).content(opened).last()
            assertNotNull(content)
            assertEquals("Hello & welcome", content.text, "An HTML-only message reads as text for replies")
            assertEquals("<p>Hello &amp; welcome</p>", content.html?.html)
            assertTrue(content.truncated && content.html?.truncated == true)
        }

    @Test
    fun theBodyIsReadOffTheCallersThread() =
        runTest {
            val parsing = CountingDispatcher()
            val content =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z",
                        "textBody": [{"partId": "1", "type": "text/html"}],
                        "htmlBody": [{"partId": "1", "type": "text/html"}],
                        "bodyValues": {"1": {"value": "<p>Hi</p>"}}}""",
                    parsing = parsing,
                ).content(opened).last()
            assertEquals("Hi", content?.text)
            assertTrue(parsing.dispatched > 0, "A megabyte of HTML must not be read on the main thread")
        }

    @Test
    fun anUnknownLoginLoadsNothing() =
        runTest {
            val stranger = opened.copy(location = opened.location.copy(accountId = "gone"))
            assertNull(bodies("").content(stranger).single())
            assertTrue(requests.isEmpty())
        }

    @Test
    fun aSecondOpenReadsTheBodyFromTheDeviceWithReceivedTimeForTrimming() =
        runTest {
            val cache = InMemoryMailCache()
            val bodies =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z", "attachments": [],
                        "textBody": [{"partId": "1", "type": "text/plain"}],
                        "bodyValues": {"1": {"value": "Kept text"}}}""",
                    cache,
                )
            bodies.content(opened).last()
            val again = bodies.content(opened).last()
            assertEquals("Kept text", again?.text)
            assertEquals(1, requests.size, "The second open sends nothing")
            cache.trim(CacheKind.Body, TrimCutoffs(Instant.parse("2026-10-05T00:00:00Z").toEpochMilliseconds()))
            assertTrue(cache.readAll("ada", CacheKind.Body).isEmpty(), "Older bodies can be trimmed")
        }

    @Test
    fun aBodySavedBeforeFilesWereFetchedLoadsAgain() =
        runTest {
            val bodies =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z",
                        "textBody": [{"partId": "1", "type": "text/plain"}],
                        "bodyValues": {"1": {"value": "Old copy"}}}""",
                )
            bodies.content(opened).last()
            bodies.content(opened).last()
            assertEquals(2, requests.size, "A copy without an attachments list is not trusted")
            assertTrue("\"attachments\"" in requests.first() && "\"cid\"" in requests.first(), requests.first())
            assertTrue("header:List-Unsubscribe:asURLs" in requests.first(), requests.first())
            assertTrue("\"from\"" in requests.first(), "A saved body tells who sent it")
            assertTrue("header:Authentication-Results:asRaw:all" in requests.first(), requests.first())
        }

    @Test
    fun cidImagesAreInlinedAndOnlyRealFilesAreListed() =
        runTest {
            val content =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z",
                        "textBody": [{"partId": "1", "type": "text/html"}],
                        "htmlBody": [{"partId": "1", "type": "text/html"}],
                        "bodyValues": {"1": {"value": "<p>Hi</p><img src=\"cid:logo@x\">"}},
                        "attachments": [
                          {"partId": "2", "blobId": "b-logo", "type": "image/png", "size": 3, "cid": "logo@x"},
                          {"partId": "3", "blobId": "b-pdf", "name": "plan.pdf", "type": "application/pdf", "size": 9}],
                        "header:List-Unsubscribe:asURLs": ["https://lists.example.org/u/1"],
                        "header:List-Unsubscribe-Post:asText": "List-Unsubscribe=One-Click",
                        "header:List-Id:asText": "Plans <plans.example.org>"}""",
                    files = mapOf("b-logo" to byteArrayOf(1, 2, 3)),
                ).content(opened).last()
            assertNotNull(content)
            assertEquals("""<p>Hi</p><img src="data:image/png;base64,AQID">""", content.html?.html)
            assertEquals(listOf("plan.pdf"), content.attachments.map { it.name })
            assertEquals("https://lists.example.org/u/1", content.unsubscribe?.web)
            assertEquals("Plans", content.listName)
        }

    @Test
    fun aSavedBodyShowsItsTextBeforeItsImagesDownload() =
        runTest {
            val bodies =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z", "attachments": [],
                        "htmlBody": [{"partId": "1", "type": "text/html"},
                          {"partId": "2", "blobId": "b-logo", "type": "image/png", "size": 3, "cid": "logo"}],
                        "bodyValues": {"1": {"value": "<p>Hi</p><img src='cid:logo'>"}}}""",
                    InMemoryMailCache(),
                    files = mapOf("b-logo" to byteArrayOf(1, 2, 3)),
                )
            bodies.content(opened).last()
            val versions = bodies.content(opened).toList()
            assertEquals(1, requests.size, "The second open reads the body from the device")
            assertEquals(
                listOf("<p>Hi</p><img src='cid:logo'>", "<p>Hi</p><img src='data:image/png;base64,AQID'>"),
                versions.map { it?.html?.html },
                "The text shows before the image arrives",
            )
        }

    @Test
    fun aCidImageThatFailsToDownloadKeepsItsAddress() =
        runTest {
            val content =
                bodies(
                    """{"id": "e1", "receivedAt": "2026-10-04T09:30:00Z", "attachments": [],
                        "htmlBody": [{"partId": "1", "type": "text/html"},
                          {"partId": "2", "blobId": "gone", "type": "image/gif", "cid": "pic"}],
                        "bodyValues": {"1": {"value": "<img src='cid:pic'>"}}}""",
                ).content(opened).last()
            assertEquals("<img src='cid:pic'>", content?.html?.html)
        }

    /** Runs each block at once, counting how often work was sent to it. */
    private class CountingDispatcher : CoroutineDispatcher() {
        var dispatched = 0

        override fun dispatch(
            context: CoroutineContext,
            block: Runnable,
        ) {
            dispatched++
            block.run()
        }
    }
}
