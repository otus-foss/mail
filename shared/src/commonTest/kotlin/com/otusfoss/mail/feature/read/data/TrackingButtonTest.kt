package com.otusfoss.mail.feature.read.data

import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailBodyValue
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.tracking.domain.DeliveryStage
import com.otusfoss.mail.core.tracking.domain.Shipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class TrackingButtonTest {
    private val ups = "https://www.ups.com/track?tracknum=1Z999AA10123456784"
    private val dpd = "https://my.dpd.de/redirect.aspx?action=1&parcelno=01234567890123"
    private val body = """<p>Expected delivery: December 10, 2026</p><a href="$dpd"><b>Track</b> your package</a>"""
    private val shop = MailSender("Shop", "shipment@zara.com", brandDomain = "zara.com")

    private fun read(
        html: String,
        sender: MailSender = shop,
        htmlOnly: Boolean = true,
    ): Shipment? {
        val part = EmailBodyPart("1", type = "text/html")
        val email =
            EmailObject(
                id = "1",
                receivedAt = "2026-12-08T12:12:00Z",
                subject = "Your order is on its way",
                textBody = if (htmlOnly) listOf(part) else listOf(EmailBodyPart("2", type = "text/plain")),
                htmlBody = listOf(part),
                bodyValues = mapOf("1" to EmailBodyValue(html), "2" to EmailBodyValue("Thanks for your order")),
            )
        return email.toMessageContent(sender).shipment
    }

    @Test
    fun aCarrierButtonCanSupplyTheMissingNumberInBothKindsOfHtmlBody() {
        val parcel = assertNotNull(read(body))
        assertEquals("DPD", parcel.carrier)
        assertEquals("01234567890123", parcel.number)
        assertEquals(DeliveryStage.InTransit, parcel.stage)
        assertEquals(
            "2026-12-10",
            parcel.expectedArrival
                ?.day
                ?.date
                ?.toString(),
        )
        assertEquals(dpd, parcel.url)
        assertEquals(dpd, read(body, htmlOnly = false)?.url)
        assertEquals(ups, read(body.replace(dpd, ups))?.url)
        assertEquals(ups, read("""<a href="$ups">Sendung verfolgen</a>""")?.url)
        assertEquals(dpd, read(body + "<p>DPD Sendungsnummer: 01234567890123</p>")?.url)
        assertEquals(dpd, read("""<a href="$dpd">Track &amp; Trace</a>""")?.url)
        val speedPak = "https://www.orangeconnex.com/tracking?language=en&trackingnumber=ES1234567890123US0101234567N"
        assertEquals(speedPak, read("""<a href="${speedPak.replace("&", "&amp;")}">查看物流</a>""")?.url)
    }

    @Test
    fun noHiddenDuplicateOrAmbiguousButtonCanChangeTheDestination() {
        listOf(
            """<div hidden>$body</div>""",
            """<!-- $body -->""",
            """<template>$body</template>""",
            """<a href="$dpd"><span style="display:none">Track</span></a>""",
            """<a hidden href="$dpd">Track</a>""",
            """<a href="$dpd">Unsubscribe</a>""",
            """<a href="$dpd" href="$ups">Track</a>""",
            """<a href="$dpd">Track""",
            """<a href="$dpd"><img src="https://example.org/track" alt="Track"></a>""",
            """$body<a href="$ups">Track</a>""",
            """$body<p>UPS tracking: 1Z999AA10123456784</p>""",
            """$body<p>BRT tracking: 01234567890123</p>""",
            """$body<a href="https://services.brt.it/it/process-code?CD=01234567890123">Track</a>""",
        ).forEach { assertNull(read(it), it) }
    }

    @Test
    fun buttonOnlyTrackingRequiresTheExactOfficialUrlAndAVerifiedKnownSender() {
        listOf(
            dpd.replace("https", "http"),
            dpd.replace("dpd.de", "dpd.de.fake.example"),
            dpd.replace("dpd.de", "dpd.de@fake.example"),
            dpd.replace("parcelno=", "redirect="),
            "$dpd&next=evil",
            "https://example.org/?url=$dpd",
            ups.dropLast(1) + "3",
        ).forEach { assertNull(read(body.replace(dpd, it)), it) }
        assertNull(read(body, shop.copy(brandDomain = null)))
        assertNull(read(body, shop.copy(brandDomain = "hm.com")))
        assertNull(read(body, MailSender("Seller", "alias@members.ebay.de", brandDomain = "members.ebay.de")))
        assertNull(read(body, MailSender("Carrier", "mail@ups.com", brandDomain = "ups.com")))
        val unknown = MailSender("Shop", "mail@shop.example", brandDomain = "shop.example")
        assertNull(read(body, unknown))
        assertNull(read(body.replace(dpd, ups), unknown))
    }
}
