package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.data.toMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.mayHaveShipment
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaConnections
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.single
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CachedShipmentTest {
    private val requests = mutableListOf<String>()
    private val notice =
        EmailObject(
            id = "e1",
            receivedAt = "2026-12-10T09:30:00Z",
            subject = "Ihre Sendung wurde zugestellt",
            from = listOf(EmailAddress(email = "no-reply@planzergroup.com")),
            authenticationResults = listOf("mx.example.org; dmarc=pass header.from=planzergroup.com"),
            preview = "Grüezi, Ihre Sendung von example.org wurde zugestellt.",
        ).toMessage(OPENED_MESSAGE.location, TimeZone.UTC, "example.org")

    private fun bodies(text: String): JmapMessageBodies {
        val connections =
            adaConnections(DOWNLOAD_SESSION) { request ->
                requests += request
                val email = """{"id":"e1","receivedAt":"2026-12-10T09:30:00Z","attachments":[],
                    "textBody":[{"partId":"1","type":"text/plain"}],
                    "bodyValues":{"1":{"value":"$text"}}}"""
                val sized = """{"id":"e1","textBody":[{"partId":"1","type":"text/plain","size":1000}]}"""
                val row = if ("bodyValues" in request) email else sized
                """{"methodResponses":[["Email/get",{"state":"e","list":[$row]},"c0"]]}"""
            }
        return JmapMessageBodies(connections, AccountMailCache(InMemoryMailCache()))
    }

    @Test
    fun aVisibleRowFindsTheNumberAfterNormalPrefetchWithoutAnotherRequest() =
        runTest {
            val reader = bodies("Zustelladresse: Beispielweg 1. Sendungsnummer: 12345.0012345678")
            assertNull(notice.previewShipment())
            assertTrue(notice.mayHaveShipment(emptySet()))
            val tracking = async { reader.cachedShipment(notice).single() }
            yield()
            assertTrue(requests.isEmpty())
            reader.prefetch(listOf(notice))
            val shipment = assertNotNull(tracking.await())
            assertEquals("12345.0012345678", shipment.number)
            assertEquals(DeliveryStage.Delivered, shipment.stage)
            assertEquals(2, requests.size)
            requests.clear()
            assertEquals(shipment.url, reader.cachedShipment(notice).single()?.url)
            assertEquals(
                shipment.url,
                reader
                    .content(notice)
                    .single()
                    ?.shipment
                    ?.url,
            )
            val unverified = notice.copy(sender = notice.sender.copy(brandDomain = null))
            assertFalse(unverified.mayHaveShipment(emptySet()))
            assertNull(reader.cachedShipment(unverified).single())
            assertTrue(requests.isEmpty())
        }

    @Test
    fun linkedNoticesCanStillReportDeliveryButRepliesStayOut() =
        runTest {
            val reader = bodies("Sendungsnummer: 12345.0012345678")
            val linked = notice.copy(references = listOf("earlier@planzergroup.com"))
            assertNotNull(reader.content(linked).single()?.shipment)
            val reply = linked.copy(subject = "Ré: ${linked.subject}")
            assertNull(reader.cachedShipment(reply).single())
            assertNull(reader.content(reply).single()?.shipment)
        }

    @Test
    fun openingAShopMessageMakesItsUpsNumberAvailableToTheSameAccountOnly() =
        runTest {
            val reader = bodies("UPS tracking: 1Z999AA10123456784")
            val shop =
                notice.copy(
                    subject = "Your package has shipped",
                    sender = MailSender("Shop", "mail@shop.example", brandDomain = "shop.example"),
                )
            val other = shop.copy(location = shop.location.copy(accountId = "other"))
            val unrelated = backgroundScope.async { reader.cachedShipment(other).single() }
            assertTrue(shop.mayHaveShipment(emptySet()))
            val opened = assertNotNull(reader.content(shop).single()?.shipment)
            val cached = assertNotNull(reader.cachedShipment(shop).single())
            assertEquals("UPS", cached.carrier)
            assertEquals("shop.example", cached.groupingDomain)
            assertEquals(opened.url, cached.url)
            assertFalse(unrelated.isCompleted)
            assertEquals(1, requests.size)
        }
}
