package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShipmentTest {
    private fun verified(domain: String) = MailSender("Sender", "mail@$domain", brandDomain = domain)

    private fun find(
        text: String,
        sender: MailSender? = verified("shop.example"),
    ) = findShipment(sender, "", listOf(text))

    @Test
    fun checkedNumbersWorkInShopMailAndRejectAnIncorrectDigit() {
        listOf(
            "UPS" to "1Z999AA10123456784",
            "DHL" to "123456789016",
            "DHL" to "00340434161094000007",
            "DHL Express" to "3318810025",
            "FedEx" to "986578788855",
            "USPS" to "03071790000523483741",
        ).forEach { (carrier, id) ->
            val label = "$carrier tracking number: "
            assertEquals(carrier, find(label + id)?.carrier, id)
            val wrong = id.dropLast(1) + (id.last().digitToInt() + 1) % 10
            assertNull(find(label + wrong, verified("amazon.de")), wrong)
        }
    }

    @Test
    fun internationalPostUsesTheIssuerAndValidatesThePostalCheckDigit() {
        mapOf(
            "CH" to "Swiss Post",
            "CN" to "China Post",
            "GB" to "Royal Mail",
            "DE" to "DHL",
            "US" to "USPS",
            "CA" to "Canada Post",
            "AT" to "Austrian Post",
            "FR" to "La Poste",
            "NL" to "PostNL",
            "BE" to "bpost",
            "IT" to "Poste Italiane",
            "ES" to "Correos",
            "CV" to "Correios de Cabo Verde",
            "CF" to "SOCAPOST",
            "AU" to "Australia Post",
            "CZ" to "Česká pošta",
            "FI" to "Posti",
            "HK" to "Hongkong Post",
            "IE" to "An Post",
            "JP" to "Japan Post",
            "KR" to "Korea Post",
            "NZ" to "NZ Post",
            "PL" to "Poczta Polska",
            "PT" to "CTT",
            "SE" to "PostNord",
            "SG" to "SingPost",
            "TW" to "Chunghwa Post",
        ).forEach { (country, carrier) ->
            assertEquals(carrier, find("Numéro de suivi : RB123456785$country")?.carrier, country)
            assertNull(find("Sendungsnummer: RB123456786$country"))
        }
        assertNull(find("Tracking: RB123456785XX"))
    }

    @Test
    fun aKnownShopCanNameARegionalOrCrossBorderCarrier() {
        mapOf(
            "Planzer" to "0815471108154711",
            "DPD" to "01234567890123",
            "GLS" to "12345678901",
            "Hermes" to "H1234567890123456789",
            "DHL" to "JJD0099999999",
            "Cainiao" to "LP00123456789012",
            "YunExpress" to "YT2621200705470145",
            "4PX" to "4PX3001234567890CN",
            "Yanwen" to "UH183870291YP",
            "SF Express" to "SF3133990083993",
        ).forEach { (carrier, id) ->
            val text = "$carrier Tracking-ID: $id"
            val found = find(text, verified("mail.aliexpress.com"))
            assertEquals(id, found?.number, carrier)
            assertTrue(found!!.url.startsWith("https://"))
            assertNull(find(text), carrier)
            assertNull(find(text, verified("aliexpress.com.fake.example")), carrier)
        }
    }

    @Test
    fun aCarrierCanOmitItsNameButAFromAddressAloneDoesNotProveIt() {
        val text = "Ihre Sendungsnummer: 99.35.123456.12345678"
        val post = verified("info.post.ch")
        assertEquals(
            "https://www.post.ch/swisspost-tracking?formattedParcelCodes=993512345612345678",
            find(text, post)?.url,
        )
        assertNull(find(text, post.copy(brandDomain = null)))
        assertNull(find(text, post.copy(address = "user@evil.example")))
        assertNull(find(text, verified("notpost.ch")))
        assertNull(find(text, verified("ups.com")))
        assertEquals("Planzer Paket", find("Sendungsnummer: 0815471108154711", verified("planzer-paket.ch"))?.carrier)
    }

    @Test
    fun everyNumberNeedsDmarcAndPreviewNumbersNeedAnEnd() {
        val ups = "UPS tracking: 1Z999AA10123456784"
        assertNull(find(ups, null))
        assertNull(find(ups, verified("ups.com").copy(brandDomain = null)))
        val sender = verified("aliexpress.com")
        val text = "Tracking: LP00123456789012"
        assertNull(findShipment(sender, "", listOf(text), preview = true))
        assertNull(findShipment(sender, "", listOf("$text…"), preview = true))
        assertNull(findShipment(sender, "", listOf("$text ... "), preview = true))
        assertNull(find("$text-12", sender))
        assertNull(find("$text.12", sender))
        assertEquals("Cainiao", findShipment(sender, "", listOf("$text."), preview = true)?.carrier)
        assertEquals("UPS", find("international ".repeat(100) + ups)?.carrier)
        assertNull(find("$ups ${"1234567890, ".repeat(100)}Tracking: RB123456785CH"))
    }

    @Test
    fun unrelatedNumbersAndAmbiguousShipmentsStayOut() {
        listOf(
            "Order number: 1Z999AA10123456784",
            "Invoice RB123456785CH",
            "Sendung: Rechnung 99.35.123456.12345678",
            "DHL parcel phone: +3318810025",
            "FedEx package order #986578788855",
            "DHL tracking: 33188100250",
            "Track your package https://evil.example/1Z999AA10123456784",
            "Sendung RB123456785CH und Sendung RB123456785CN",
            "Tracking: 1Z999AA10123456784XXX",
            "DHL Tracking: 0000000000",
        ).forEach { assertNull(find(it, verified("galaxus.ch")), it) }
        assertNull(findShipment(verified("shop.example"), "AW: Sendungsnummer RB123456785CH", emptyList()))
    }

    @Test
    fun localLabelsAndGroupedNumbers() {
        val shop = verified("galaxus.ch")
        assertEquals("Swiss Post", find("Sendungs-Nr.: 99.35.123456.12345678", shop)?.carrier)
        assertEquals("China Post", find("运单号：RB123456785CN", shop)?.carrier)
        assertEquals("Royal Mail", find("Numero di spedizione: RB 123456785 GB", shop)?.carrier)
        assertEquals("UPS", find("UPS Tracking: 1Z 999 AA1 01 2345 6784", shop)?.carrier)
        assertNull(find("Shipment: ABCD1234", shop))
        val conflict = findShipment(shop, "Your package was delivered", listOf("Tracking: RB123456785CN. In transit."))
        assertNull(conflict?.stage)
    }

    @Test
    fun planzerKeepsTheDotAndNeedsAKnownSender() {
        val text = "Sendungsnummer:\n12345.0012345678"
        val planzer = verified("mail.planzer.ch")
        val shipment = find(text, planzer)
        assertEquals("12345.0012345678", shipment?.number)
        assertEquals("Planzer Paket", shipment?.carrier)
        assertEquals("https://www.planzer-paket.ch/de/empfangen/", shipment?.url)
        assertEquals(shipment?.url, find(text, verified("planzergroup.com"))?.url)
        assertNull(find(text, verified("planzergroup.com.fake.example")))
        assertNull(find(text, verified("fakeplanzergroup.com")))
        assertNull(find(text, verified("example.org")))
        assertNull(find(text, verified("ups.com")))
        assertNull(find(text + "9", planzer))
        assertNull(find("Bestellnummer: 12345.0012345678", planzer))
        assertNull(findShipment(planzer, "", listOf(text), preview = true))
    }

    @Test
    fun forwardsKeepTheActualSendersTrustAndRejectReplies() {
        val personal = verified("example.org")
        val ups = listOf("From: UPS <info@ups.com>\nUPS Tracking: 1Z999AA10123456784")
        val unchecked = listOf("From: Planzer <mail@planzer.ch>\nSendungsnummer: 12345.0012345678")
        listOf(
            "Fwd:",
            "FW:",
            "Wg:",
            "WG: Fwd[2]:",
            "TR:",
            "RV:",
            "I:",
            "PD:",
            "Doorst:",
            "Enc:",
            "VB:",
            "VL:",
            "转发：",
            "轉寄:",
            "転送:",
            "전달:",
            "Tr: Fwd: 轉發：",
        ).forEach { prefix ->
            val subject = "$prefix Your parcel has shipped"
            assertNull(findShipment(personal, subject, ups))
            val parcel = findShipment(personal, subject, ups, trackForwards = true)
            assertEquals("UPS", parcel?.carrier)
            assertEquals("example.org", parcel?.groupingDomain)
            assertEquals(DeliveryStage.InTransit, parcel?.stage)
            assertNull(findShipment(personal.copy(brandDomain = null), subject, ups, trackForwards = true))
            assertNull(findShipment(personal, subject, unchecked, trackForwards = true))
            val shop = verified("galaxus.ch")
            assertEquals("Planzer Paket", findShipment(shop, subject, unchecked, trackForwards = true)?.carrier)
        }
        listOf(
            "RE:",
            "AW: WG:",
            "Fwd: Re:",
            "Ré:",
            "RIF:",
            "Odp:",
            "SV:",
            "VS:",
            "TR: Rép:",
            "Fwd: SV:",
            "回复：",
            "转发: 答复:",
            "回覆：",
            "返信:",
            "답장:",
            "VB: Odp[2]:",
        ).forEach {
            assertNull(findShipment(personal, it, ups))
            assertNull(findShipment(personal, it, ups, trackForwards = true))
        }
    }

    @Test
    fun progressUsesTheStageInTheMessage() {
        mapOf(
            "Die Sendung wurde elektronisch angekündigt" to DeliveryStage.Announced,
            "Ihre Sendung ist unterwegs" to DeliveryStage.InTransit,
            "Your package is out for delivery" to DeliveryStage.OutForDelivery,
            "Le colis a été livré" to DeliveryStage.Delivered,
            "Il pacco è in consegna" to DeliveryStage.OutForDelivery,
            "Il pacco è stato consegnato" to DeliveryStage.Delivered,
            "Zásilka byla doručena" to DeliveryStage.Delivered,
            "Paketet är på väg" to DeliveryStage.InTransit,
            "Lähetys on jakelussa" to DeliveryStage.OutForDelivery,
            "配達完了" to DeliveryStage.Delivered,
            "貨件已簽收" to DeliveryStage.Delivered,
            "包裹已签收" to DeliveryStage.Delivered,
        ).forEach { (text, stage) ->
            val mail = findShipment(verified("shop.example"), text, listOf("Tracking: RB123456785CN"))
            assertEquals(stage, mail?.stage, text)
        }
        listOf(
            "Not delivered",
            "Wird morgen zugestellt",
            "Once delivered",
            "Out for delivery or in transit",
            "未签收",
            "未簽收",
            "Paketet har inte levererats",
            "Zásilka nebyla doručena",
            "Lähetys ei ole jakelussa",
        ).forEach {
            assertNull(deliveryStage(it), it)
        }
    }
}
