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
        assertEquals(
            "2026-12-10",
            shipment.expectedArrival
                ?.day
                ?.date
                ?.toString(),
        )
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
        assertEquals(
            "2026-10-19",
            shipment
                ?.expectedArrival
                ?.day
                ?.date
                ?.toString(),
        )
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
        assertEquals(
            "2026-11-02",
            shipment
                ?.expectedArrival
                ?.day
                ?.date
                ?.toString(),
        )
        assertNull(shipment?.stage)
    }

    @Test
    fun gmailParcelDeliveryReadsTheAssociatedOrderAndWindow() {
        val html = """
            <script type="application/ld+json">
            {"@context":"https://schema.org","@type":"ParcelDelivery",
             "carrier":{"@type":"Organization","name":"FedEx"},"trackingNumber":"986578788855",
             "expectedArrivalFrom":"2026-12-10T14:00:00+01:00","expectedArrivalUntil":"2026-12-10T16:00:00+01:00",
             "partOfOrder":{"@type":"Order","orderNumber":"176057","orderStatus":"http://schema.org/OrderInTransit"}}
            </script>
            <p>Thanks for ordering.</p>
        """
        val shipment = assertNotNull(read(html))
        assertEquals("https://www.fedex.com/fedextrack/?trknbr=986578788855", shipment.url)
        assertEquals(DeliveryStage.InTransit, shipment.stage)
        assertEquals(
            "2026-12-10",
            shipment.expectedArrival
                ?.day
                ?.date
                ?.toString(),
        )
        assertEquals("14:00", shipment.expectedArrival?.start?.toString())
        assertEquals("16:00", shipment.expectedArrival?.end?.toString())
        assertNull(read(html.replace("partOfOrder", "relatedTo"))?.stage)
        assertNull(read(html.replace("986578788855", "3453291231")))
        val event = """"deliveryStatus":{"description":"Out for delivery"},"partOfOrder""""
        assertEquals(DeliveryStage.OutForDelivery, read(html.replace("\"partOfOrder\"", event))?.stage)
    }

    @Test
    fun microdataReadsOrderStatusOnlyInsidePartOfOrder() {
        val html = """
            <div itemscope itemtype="https://schema.org/ParcelDelivery">
              <meta itemprop="trackingNumber" content="3SABCD3427702">
              <meta itemprop="expectedArrivalUntil" content="2026-12-10">
              <div itemprop="partOfOrder" itemscope itemtype="http://schema.org/Order">
                <link itemprop="orderStatus" href="https://schema.org/OrderDelivered">
              </div>
            </div>
            <p>Order details</p>
        """
        val shipment = assertNotNull(read(html))
        assertEquals("PostNL", shipment.carrier)
        assertEquals(DeliveryStage.Delivered, shipment.stage)
        assertNull(shipment.expectedArrival)
        assertNull(read(html.replace("partOfOrder", "unrelated"))?.stage)
        assertNull(read(html.replace("schema.org/Order\"", "schema.org/ParcelDelivery\""))?.stage)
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

    @Test
    fun largeMarkupFieldsAreRejectedBeforeTheCarrierSearch() {
        val id = "YT2621200705470145"
        val html = """
            <script type="application/ld+json">
            {"@type":"ParcelDelivery","trackingNumber":"$id","deliveryStatus":"In transit",
             "trackingUrl":"https://www.yuntrack.com/Track/Detail?id=$id"}
            </script>
        """
        assertEquals(id, read(html)?.number)
        assertNull(read(html.replaceFirst(id, " ".repeat(500) + id)))
        assertNull(read(html.replace("In transit", "In transit ".repeat(1000))))
        assertNull(read(html.replace("id=", "a".repeat(50_000) + "id=")))
        val markup = """
            <div itemscope itemtype="https://schema.org/ParcelDelivery">
              <meta itemprop="trackingNumber" content="$id">
              <meta itemprop="trackingUrl" content="https://www.yuntrack.com/${"a".repeat(10_000)}?id=$id">
            </div>
        """
        assertNull(read(markup))
    }

    @Test
    fun twoDifferentNumbersInOneItemLeaveNeither() {
        val html = """
            <div itemscope itemtype="https://schema.org/ParcelDelivery">
              <meta itemprop="trackingNumber" content="12345.0012345678">
              <meta itemprop="trackingNumber" content="12345.0012345678">
            </div>
        """
        assertEquals("12345.0012345678", read(html)?.number)
        assertNull(read(html.replaceFirst("12345.0012345678", "12345.0087654321")))
    }

    @Test
    fun aFieldGivenTwiceCountsOnceAndTwoValuesDoNot() {
        val item = """<div itemscope itemtype="https://schema.org/ParcelDelivery">
            <meta itemprop="carrier" content="Planzer Paket"><meta itemprop="carrier" content="Planzer Paket">
            <meta itemprop="trackingNumber" content="0815471108154711">
            <meta itemprop="expectedArrivalUntil" content="2026-11-02">
            <meta itemprop="expectedArrivalUntil" content="2026-11-02"></div>"""

        assertEquals("Planzer Paket", read(item)?.carrier)
        assertNotNull(read(item)?.expectedArrival)
        assertNull(read(item.replaceFirst("2026-11-02", "2026-11-09"))?.expectedArrival)
    }

    @Test
    fun aDifferentNumberAfterManyRepeatsStillLeavesNeither() {
        val numbers = List(MAX_PARCELS) { """"12345.0012345678"""" }.plus(""""12345.0087654321"""").joinToString()
        val html = """<script type="application/ld+json">
            {"@type":"ParcelDelivery","trackingNumber":[$numbers]}</script>"""

        assertNull(read(html))
    }

    @Test
    fun scriptsShareOneLimitWithMicrodata() {
        val numbers = List(MAX_PARCELS) { """"RB${it}23456785GB"""" }.joinToString()
        val html = """
            <div itemscope itemtype="https://schema.org/ParcelDelivery">
              <meta itemprop="trackingNumber" content="12345.0012345678">
            </div>
            <script type="application/ld+json">
            {"@type":"ParcelDelivery","trackingNumber":[$numbers]}
            </script>
        """
        assertEquals(MAX_PARCELS, parcelMarkup(html).size)
        assertNull(read(html))
    }
}
