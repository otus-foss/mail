package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ParcelMarkupTest {
    private val shop = MailSender("Shop", "orders@digitec.ch", brandDomain = "digitec.ch")

    private fun read(
        html: String,
        sender: MailSender? = shop,
    ) = EmailObject(
        id = "1",
        receivedAt = "2026-10-01T12:00:00Z",
        htmlBody = listOf(EmailBodyPart("1", type = "text/html")),
        bodyValues = mapOf("1" to EmailBodyValue(html)),
    ).toMessageContent(sender).shipment

    @Test
    fun planzerGroupTrackingWorksWithRemoteImagesAndListHeaders() {
        val sender = MailSender("Planzer Paket", "no-reply@planzergroup.com", brandDomain = "planzergroup.com")
        val part = EmailBodyPart("1", type = "text/html")
        val html = """
            <img src="https://images.example.org/truck.jpg">
            <h2>Ihre Sendung ist unterwegs zu Ihnen</h2>
            <p>Grüezi</p><p>Ihre Sendung von example.org ist unterwegs zu Ihnen.</p>
            <p>Zustelltag: Donnerstag, 10. Dezember 2026</p>
            <p>Zustelladresse: Beispielweg 1, 8000 Zürich</p>
            <p>Zustellmethode: Gemäss Absender ohne Unterschrift</p>
            <p><b>Sendungsnummer:</b></p><p>12345.0012345678</p>
            <a href="https://example.org/portal">Empfängerportal</a>
        """
        val email =
            EmailObject(
                id = "1",
                receivedAt = "2026-12-10T09:30:00Z",
                subject = "Ihre Sendung ist unterwegs zu Ihnen",
                textBody = listOf(part),
                htmlBody = listOf(part),
                bodyValues = mapOf("1" to EmailBodyValue(html)),
                listUnsubscribe = listOf("https://example.org/unsubscribe"),
            )
        val content = email.toMessageContent(sender)
        assertTrue(assertNotNull(content.html).remoteContent)
        assertNotNull(content.unsubscribe)
        assertNull(content.signInCode)
        val shipment = assertNotNull(content.shipment)
        assertEquals("12345.0012345678", shipment.number)
        assertEquals("2026-12-10", shipment.expectedArrival?.day?.toString())
        assertEquals(DeliveryStage.InTransit, shipment.stage)
        assertEquals("https://www.planzer-paket.ch/de/empfangen/", shipment.url)
        assertNull(email.toMessageContent(sender.copy(brandDomain = null)).shipment)
    }

    @Test
    fun nestedOrderUsesStructuredDetailsButNeverOpensTheSuppliedUrl() {
        val html = """
            <script type="application/ld+json">
            {"@graph":[{"@type":"Order","orderDelivery":{"@type":"ParcelDelivery",
            "provider":{"name":"YunExpress"},"trackingNumber":"YT2621200705470145",
            "trackingUrl":"https://www.yuntrack.com@evil.example/path?YT2621200705470145",
            "deliveryStatus":[{"description":"In transit"},{"description":"Out for delivery"}],
            "expectedArrivalUntil":"2026-10-19"}}]}</script>
            <p>Items shipped</p>
        """
        val shipment = read(html)
        assertEquals("https://www.yuntrack.com/Track/Detail?id=YT2621200705470145", shipment?.url)
        assertEquals("2026-10-19", shipment?.expectedArrival?.day?.toString())
        assertEquals(DeliveryStage.OutForDelivery, shipment?.stage)
        assertNull(read(html, sender = null))
        assertNull(read(html + "<p>Tracking: RB123456785CH</p>"))
    }

    @Test
    fun microdataReadsOnlyShipmentProperties() {
        val html = """
            <div itemscope itemtype="http://schema.org/Order">
              <meta itemprop="orderNumber" content="1234567890">
              <div itemprop="orderDelivery" itemscope itemtype="https://schema.org/ParcelDelivery">
                <div itemprop="carrier" itemscope itemtype="https://schema.org/Organization">
                  <span itemprop="name">Planzer Paket</span>
                </div>
                <meta content="0815471108154711" itemprop="trackingNumber" />
                <time itemprop="expectedArrivalUntil" datetime="2026-11-02"></time>
              </div>
            </div>
        """
        val shipment = read(html)
        assertEquals("Planzer Paket", shipment?.carrier)
        assertEquals("0815471108154711", shipment?.number)
        assertEquals("2026-11-02", shipment?.expectedArrival?.day?.toString())
        assertNull(shipment?.stage)
    }

    @Test
    fun malformedMetadataAndHiddenPreviewsDoNotBlockVisibleTracking() {
        val deep = "[".repeat(10000) + "trackingNumber"
        val html = """
            <script type="application/ld+json">$deep</script>
            <script type="application/ld+json">{invalid}</script>
            <div hidden>Tracking: RB123456785CH</div>
            <p>UPS Tracking: <b>1Z999AA10123456784</b></p>
        """
        assertEquals("UPS", read(html)?.carrier)
        assertNull(read("<script type='application/ld+json'>trackingNumber"))
        assertNull(read("trackingNumber <"))
    }

    @Test
    fun validCarrierUrlCanIdentifyTheCarrierButLookalikesCannot() {
        val html = """
            <script type="application/ld+json">
            {"@type":"ParcelDelivery","trackingNumber":"01234567890123",
              "trackingUrl":"https://tracking.dpd.de/parcelstatus?query=01234567890123"}
            </script>
        """
        assertEquals("DPD", read(html)?.carrier)
        assertNull(read(html.replace("dpd.de", "dpd.de.fake.example")))
        assertNull(read(html.replace("https:", "javascript:")))
        assertNull(read(html.replace("01234567890123", "01234567890123&redirect=evil")))
    }
}
