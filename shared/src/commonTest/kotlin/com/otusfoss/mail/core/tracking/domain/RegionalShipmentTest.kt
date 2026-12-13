package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Examples from the carriers' guides and synthetic IDs with the same shapes. See docs/tracking.md. */
class RegionalShipmentTest {
    private fun sender(domain: String) = MailSender("Delivery", "orders@$domain", brandDomain = domain)

    private fun find(
        text: String,
        domain: String = "shop.galaxus.ch",
    ) = findShipment(sender(domain), "Your shipment", listOf(text))

    @Test
    fun swissLettersParcelsAndCouriersKeepTheRightCarrier() {
        listOf("99.12.123456.12345678", "98.35.123456.12345678", "97.00.123456.12345678").forEach { id ->
            val shipment = assertNotNull(find("Sendungsnummer: $id", "mail.post.ch"))
            assertEquals("Swiss Post", shipment.carrier)
            assertEquals(id.replace(".", ""), shipment.number)
            assertNull(find("Swiss Post Sendungsnummer: $id", "unknown.example"))
        }
        val quickpac = assertNotNull(find("Paketnummer: 44.00.123456.12345678", "quickpac.ch"))
        assertEquals("https://quickpac.ch/de/tracking?identcode=440012345612345678", quickpac.url)
        assertNull(find("Sendungsnummer: 44.00.123456.12345678", "post.ch"))
        assertNull(find("Quickpac Sendungsnummer: 99.00.123456.12345678"))
        assertNull(find("Sendungsnummer: 44.00.123456.12345678", "quickpac.ch.example"))
    }

    @Test
    fun swissDhlAndGermanLetters() {
        assertEquals("DHL", find("Sendungsverfolgungsnummer: 5108 7693037816", "dhl.ch")?.carrier)
        assertEquals("DHL Express", find("Tracking-ID: 3318810025", "dhlparcel.ch")?.carrier)
        assertNull(find("DHL Express Tracking-ID: 3318810026", "dhl.ch"))
        val frank = find("Internetmarke: A0 011E 78FB\n00 0001 D760", "deutschepost.de")
        assertEquals(
            "https://www.deutschepost.de/sendung/simpleQuery.html?form.sendungsnummer=A0011E78FB000001D760",
            frank?.url,
        )
        assertEquals("Deutsche Post", find("Deutsche Post Sendungsnummer: A0010B04730000000216")?.carrier)
        assertEquals("RB123456785DE", find("Deutsche Post Einschreiben: RB123456785DE110")?.number)
        assertNull(find("Deutsche Post Einschreiben: RB123456786DE110"))
    }

    @Test
    fun shopAndCarrierNoticesUseOfficialDestinations() {
        listOf(
            Notice("Amazon Logistics", "DE4533044996", "amazon.de", "track.amazon.com"),
            Notice("Amazon Logistics", "TBA324991996260", "amazon.com", "track.amazon.com"),
            Notice("PostNL", "3SABCD3427702", "postnl.nl", "www.postnl.nl"),
            Notice("bpost", "329998745632147852365873", "bpost.be", "track.bpost.cloud"),
            Notice("BRT", "12345678901234", "brt.it", "services.brt.it"),
            Notice("Poste Italiane", "050000201242", "poste.it", "www.poste.it"),
            Notice("Correos", "PQ4F6P0712345670128001K", "correos.es", "www.correos.es"),
            Notice("InPost", "873234987612340872938732", "inpost.pl", "inpost.pl"),
            Notice("Evri", "H044CA0012345678", "evri.com", "www.evri.com"),
            Notice("Chronopost", "012345678901234", "chronopost.fr", "www.chronopost.fr"),
            Notice("CNE Express", "3A5V123456789", "cne.com", "www.cne.com"),
            Notice("UBI Smart Parcel", "JDQ002445001000931503", "ubismartparcel.com", "shipper.ubismartparcel.com"),
            Notice("SunYou", "SYPL123456789", "sypost.com", "www.sypost.net"),
            Notice("J&T Express", "JT1234567890123", "jtexpress.cn", "www.jtexpress.cn"),
            Notice("SpeedPAK", "ES1234567890123US0101234567N", "orangeconnex.com", "www.orangeconnex.com"),
        ).forEach { notice ->
            val text = "${notice.carrier} tracking number: ${notice.id}."
            val shipment = assertNotNull(find(text, notice.sender), text)
            assertEquals(notice.carrier, shipment.carrier, text)
            assertEquals(notice.id, shipment.number, text)
            assertTrue(shipment.url.startsWith("https://${notice.host}/"), shipment.url)
            assertEquals(shipment.url, find(text, "orders.ikea.com")?.url, text)
            assertNull(find(text, "${notice.sender}.example"), text)
            assertNull(findShipment(sender(notice.sender).copy(brandDomain = null), "", listOf(text)), text)
            assertNull(find("Order number: ${notice.id}", notice.sender), text)
        }
    }

    @Test
    fun amazonShippingUsesLocalTrackingSitesWhenTheStoreConfirmsTheFormat() {
        listOf("UK2001003586", "A10700862793").forEach { id ->
            val text = "Your tracking ID: $id"
            val url = "https://track.amazon.co.uk/tracking/$id"
            assertEquals(url, find(text, "shipment.amazon.co.uk")?.url)
            assertEquals(url, find("Amazon Shipping $text", "ikea.com")?.url)
            assertNull(find(text, "amazon.co.uk.example"))
            assertNull(find(text, "ikea.com"))
        }
        listOf("es", "it", "fr").forEach { country ->
            val id = country.uppercase() + "1234567890"
            assertEquals("https://track.amazon.$country/tracking/$id", find("Tracking: $id", "amazon.$country")?.url)
        }
        listOf("de", "com", "com.be", "pl", "nl", "ca").forEach { country ->
            assertEquals("Amazon Logistics", find("Tracking: TBA324991996260", "amazon.$country")?.carrier)
            assertEquals("DPD", find("DPD tracking number: 01234567890123", "amazon.$country")?.carrier)
        }
        assertEquals(
            "https://inpost.pl/en/find-parcel?number=873234987612340872938732",
            find("Parcel number: 873234987612340872938732", "mail.inpost.co.uk")?.url,
        )
    }

    @Test
    fun carrierNameAndLocalLabelCanDisambiguateAnId() {
        val id = "12345678901234"
        assertNull(find("Tracking number: $id"))
        assertEquals("DPD", find("DPD Sendungsnummer: $id")?.carrier)
        assertEquals("BRT", find("Il tuo BRTcode: $id")?.carrier)
        assertEquals("Hermes", find("Hermes Paketnummer: $id")?.carrier)
        assertNull(find("DPD Sendungsnummer: $id", "brt.it"))
        assertEquals("PostNL", find("Je pakketnummer: 3SAB83691658823")?.carrier)
        assertEquals("bpost", find("Numéro de colis : JJBEA2356412012365478896541")?.carrier)
        assertEquals("InPost", find("Numer przesyłki: 873234987612340872938732", "inpost.pl")?.carrier)
        assertEquals("Correos", find("Número de envío: PQ4F6P0712345670128001K", "correos.es")?.carrier)
        assertEquals("Poste Italiane", find("Codice spedizione: 2IVC0000A00001", "poste.it")?.carrier)
        assertEquals("Chronopost", find("Chronopost numéro de colis : XY123456785FR")?.carrier)
        assertNull(find("Chronopost numéro de colis : XY123456786FR"))
        assertEquals("La Poste", find("Numéro de colis : XY123456785FR")?.carrier)
    }

    @Test
    fun internationalPostUsesTheIssuingCountryForEmsAndLocalLabels() {
        val singapore = assertNotNull(find("EMS tracking number: RB123456785SG", "shop.example"))
        assertEquals("https://www.singpost.com/track-items?tracknumber=RB123456785SG", singapore.url)
        assertEquals("shop.example", singapore.groupingDomain)
        val hk = assertNotNull(find("郵件編號：RB123456785HK", "hongkongpost.hk"))
        assertEquals("https://webapp.hongkongpost.hk/en/mail_tracking/index.html", hk.url)
        assertEquals("Japan Post", find("お問い合わせ番号：RB123456785JP")?.carrier)
        assertEquals("Korea Post", find("등기번호: RB123456785KR")?.carrier)
        assertEquals("Poczta Polska", find("Numer przesyłki: RB123456785PL")?.carrier)
        assertEquals("Česká pošta", find("Číslo zásilky: RB123456785CZ")?.carrier)
        assertEquals("PostNord", find("FÖRSÄNDELSE-ID: RB123456785SE")?.carrier)
        assertEquals("Posti", find("LÄHETYSTUNNUS: RB123456785FI")?.carrier)
        assertEquals("Austrian Post", find("ÖSTERREICHISCHE POST Sendungsnummer: RB123456785AT")?.carrier)
        assertNull(find("Singapore Post EMS tracking number: RB123456785CN"))
        assertNull(find("郵件編號：RB123456786HK"))
    }

    @Test
    fun routingDataNeverLeavesMailOrSplitsAParcel() {
        val full = "FedEx tracking number: 9611020987654312345672."
        val short = "FedEx tracking number: 987654312345672."
        val parcel = assertNotNull(find("$full $short"))
        assertEquals("https://www.fedex.com/fedextrack/?trknbr=987654312345672", parcel.url)
        assertEquals(find(full)?.number, find(short)?.number)
        val usps = find("USPS tracking: 420787459400111206206406260787. Tracking: 9400111206206406260787.")
        assertEquals("https://tools.usps.com/go/TrackConfirmAction?tLabels=9400111206206406260787", usps?.url)
        val dpd = find("DPD Sendungsnummer: 00 81827 0998 0000 0200 33 350 276 C. Paketnummer: 09980000020033.")
        assertEquals("https://my.dpd.de/redirect.aspx?action=1&parcelno=09980000020033", dpd?.url)
        assertNull(find("$short FedEx tracking: 986578788855."))
        assertNull(find("$short FedEx tracking: 9611020987654312345673."))
    }

    @Test
    fun chineseCarriersAndLocalLabels() {
        assertEquals("CNE Express", find("递一物流运单号：3A5V123456789")?.carrier)
        assertEquals("UBI Smart Parcel", find("利通智能包裹 追踪号：AU0000004494479")?.carrier)
        assertEquals("SunYou", find("顺友物流 快递单号：SY12345678901")?.carrier)
        assertEquals("J&T Express", find("极兔速递 快递单号：JT1234567890123")?.carrier)
        assertEquals("SpeedPAK", find("橙联 物流单号：EE1234567890123US0101234567N")?.carrier)
        assertNull(find("运单号：JDQ002445001000931503"))
        assertNull(find("订单号：3A5V123456789"))
        assertNull(find("顺友物流运单号：JT1234567890123"))
    }

    @Test
    fun marketplaceAliasesDoNotInheritMerchantTrust() {
        listOf(
            "marketplace.amazon.com",
            "marketplace.amazon.co.uk",
            "relay.marketplace.amazon.de",
            "members.ebay.de",
            "members.ebay.com",
        ).forEach { domain ->
            assertNull(find("DPD tracking: 01234567890123", domain), domain)
            assertNull(find("Tracking: UK2001003586", domain), domain)
            val checked = assertNotNull(find("UPS tracking: 1Z999AA10123456784", domain))
            assertEquals(domain, checked.groupingDomain, domain)
        }
        assertNull(find("Poste Italiane tracking: 050000201242", "postecertifica.it"))
        assertNull(find("CNE tracking: 3A5V123456789", "cnexps.com"))
    }

    @Test
    fun allMentionsOfTheSameIdMustAgreeOnTheCarrierAndStage() {
        val number = "01234567890123"
        val first = "DPD tracking: $number. In transit."
        val gap = "Details ".repeat(40)
        assertNull(find("$first $gap BRT tracking: $number."))
        val conflicting = assertNotNull(find("$first $gap DPD tracking: $number. Your parcel was delivered."))
        assertNull(conflicting.stage)
    }

    @Test
    fun onlyMerchantDomainsCanVouchForAnUncheckedShopNumber() {
        val text = "Quickpac Paketnummer: 44.00.123456.12345678"
        listOf(
            "manor.ch",
            "orellfuessli.ch",
            "mediamarkt.ch",
            "mediamarkt.de",
            "interdiscount.ch",
            "coop.ch",
            "migros.ch",
            "ikea.com",
            "hm.com",
            "zara.com",
            "apple.com",
        ).forEach { domain ->
            assertEquals("Quickpac", find(text, "shop.$domain")?.carrier, domain)
            assertNull(find(text, "fake$domain"), domain)
            assertNull(find(text, "$domain.example"), domain)
            assertNull(findShipment(sender(domain).copy(address = "sender@example.org"), "", listOf(text)), domain)
        }
    }
}

private class Notice(
    val carrier: String,
    val id: String,
    val sender: String,
    val host: String,
)
