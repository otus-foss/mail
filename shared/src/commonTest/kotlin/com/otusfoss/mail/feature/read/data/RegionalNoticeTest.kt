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

class RegionalNoticeTest {
    private fun read(
        domain: String,
        subject: String,
        html: String,
        verified: Boolean = true,
    ) = EmailObject(
        id = "1",
        receivedAt = "2026-12-08T10:00:00Z",
        subject = subject,
        htmlBody = listOf(EmailBodyPart("1", type = "text/html")),
        bodyValues = mapOf("1" to EmailBodyValue(html)),
    ).toMessageContent(MailSender("Delivery", "mail@$domain", brandDomain = domain.takeIf { verified })).shipment

    @Test
    fun germanShopNoticeWithAnOrderNumberAndDeliveryDate() {
        val body = """
            <p>Guten Tag Alex</p><p>Ihre Bestellung Nr. 123456789 wurde verschickt.</p>
            <table><tr><td>Sendungsnummer:</td><td><strong>44.00.123456.12345678</strong></td></tr>
            <tr><td>Voraussichtliche Lieferung:</td><td>Donnerstag, 10. Dezember 2026</td></tr></table>
            <a href="https://shop.example/redirect">Sendung verfolgen</a>
        """
        val subject = "Ihr Paket ist unterwegs"
        val shipment = assertNotNull(read("orellfuessli.ch", subject, body))
        assertEquals("https://quickpac.ch/de/tracking?identcode=440012345612345678", shipment.url)
        assertEquals(DeliveryStage.InTransit, shipment.stage)
        assertEquals(
            "2026-12-10",
            shipment.expectedArrival
                ?.day
                ?.date
                ?.toString(),
        )
        assertNull(read("orellfuessli.ch", subject, body, verified = false))
        assertNull(read("orellfuessli.ch.example.org", subject, body))
        assertNull(read("orellfuessli.ch", "Re: $subject", body))
    }

    @Test
    fun chineseMerchantMailWithAWindowAndAnUntrustedButton() {
        val body = """
            <p>订单号：109876543210</p><p>橙联 物流单号：ES1234567890123US0101234567N</p>
            <p>预计送达时间：2026年12月10日 14:00至16:30</p>
            <a href="https://www.orangeconnex.com.example/track?redirect=1">查看详情</a>
        """
        val shipment = assertNotNull(read("ebay.com", "包裹已发货", body))
        assertEquals(
            "https://www.orangeconnex.com/tracking?language=en&trackingnumber=${shipment.number}",
            shipment.url,
        )
        assertEquals(DeliveryStage.InTransit, shipment.stage)
        assertEquals("16:30", shipment.expectedArrival?.end?.toString())
        assertNull(read("example.org", "包裹已发货", body))
        assertNull(read("ebay.com", "包裹已签收", body)?.expectedArrival)
    }

    @Test
    fun aTruncatedPartCannotTurnAShortenedNumberIntoATrackingLink() {
        val shop = MailSender("Shop", "orders@temu.com", brandDomain = "temu.com")
        val text = "Cainiao tracking: LP00123456789012"
        val plain =
            EmailObject(
                id = "1",
                receivedAt = "2026-12-08T10:00:00Z",
                textBody = listOf(EmailBodyPart("1", type = "text/plain"), EmailBodyPart("2", type = "text/plain")),
                bodyValues = mapOf("1" to EmailBodyValue(text, isTruncated = true), "2" to EmailBodyValue("Thank you")),
            )
        assertNull(plain.toMessageContent(shop).shipment)
        val html =
            plain.copy(
                textBody = emptyList(),
                htmlBody = listOf(EmailBodyPart("1", type = "text/html")),
                bodyValues = mapOf("1" to EmailBodyValue("<p>$text", isTruncated = true)),
            )
        assertNull(html.toMessageContent(shop).shipment)
        val withBoundary = html.copy(bodyValues = mapOf("1" to EmailBodyValue("<p>$text.</p>", isTruncated = true)))
        assertEquals("Cainiao", withBoundary.toMessageContent(shop).shipment?.carrier)
    }

    @Test
    fun trackingLimitsApplyAcrossAllInlinePartsAndLeaveTheBodyReadable() {
        val shop = MailSender("Shop", "orders@temu.com", brandDomain = "temu.com")
        val notice = "Cainiao tracking: LP00123456789012. "

        fun multipart(
            count: Int,
            repeats: Int,
        ) = EmailObject(
            id = "1",
            receivedAt = "2026-12-08T10:00:00Z",
            textBody = List(count) { EmailBodyPart(it.toString(), type = "text/plain") },
            bodyValues =
                (0 until count).associate { index ->
                    index.toString() to EmailBodyValue(notice.repeat(repeats), isTruncated = index == 0)
                },
        ).toMessageContent(shop)

        assertEquals("Cainiao", multipart(3, 1).shipment?.carrier)
        val repeated = multipart(4, 25)
        assertNull(repeated.shipment)
        assertEquals(100, repeated.text.split("Cainiao").size - 1)
        val many = multipart(50, 1)
        assertNull(many.shipment)
        assertEquals(50, many.text.split("Cainiao").size - 1)
    }

    @Test
    fun referenceNumbersInFrenchSubjectsDoNotMarkReplies() {
        val html = "<p>Numéro de suivi : 8D00432154789</p>"
        listOf("Réf :", "Ref:").forEach { prefix ->
            val shipment = read("laposte.fr", "$prefix 8D00432154789, votre colis", html)
            assertEquals("8D00432154789", shipment?.number)
        }
        assertNull(read("laposte.fr", "Rép: Votre colis", html))
    }

    @Test
    fun regionalUpdatesAreSpecificToTheNotice() {
        val postNl = "<div>Je pakketnummer: <b>3SABCD3427702</b></div><p>Bezorgdatum: 10 december 2026</p>"
        val delivered = read("postnl.nl", "Je pakket is bezorgd", postNl)
        assertEquals(DeliveryStage.Delivered, delivered?.stage)
        assertNull(delivered?.expectedArrival)
        assertEquals(DeliveryStage.OutForDelivery, read("postnl.nl", "De bezorger is onderweg", postNl)?.stage)
        assertNull(read("postnl.nl", "Je pakket is niet bezorgd", postNl)?.stage)
        val correos = "<div>Número de envío: <b>PQ4F6P0712345670128001K</b></div>"
        assertEquals(DeliveryStage.InTransit, read("correos.es", "Envío en tránsito", correos)?.stage)
        assertEquals(DeliveryStage.OutForDelivery, read("correos.es", "Envío en reparto", correos)?.stage)
        assertEquals(DeliveryStage.Delivered, read("correos.es", "El paquete ha sido entregado", correos)?.stage)
        assertNull(read("correos.es", "El paquete no ha sido entregado", correos)?.stage)
        val inPost = "<p>Numer przesyłki: 873234987612340872938732</p><p>Data dostawy: 10 grudnia 2026</p>"
        assertEquals(DeliveryStage.Announced, read("inpost.pl", "Przesyłka zarejestrowana", inPost)?.stage)
        assertEquals(DeliveryStage.OutForDelivery, read("inpost.pl", "Wydano do doręczenia", inPost)?.stage)
        assertEquals(DeliveryStage.Delivered, read("inpost.pl", "Przesyłka została doręczona", inPost)?.stage)
        assertNull(read("inpost.pl", "Przesyłka nie została doręczona", inPost)?.stage)
    }
}
