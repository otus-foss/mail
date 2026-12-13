package com.otusfoss.mail.core.tracking.domain

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Numbers printed in the operator guides linked in docs/tracking-coverage.md. All messages are synthetic. */
class PublishedPostalNumbersTest {
    private fun read(
        text: String,
        domain: String,
    ) = findShipment(MailSender("Post", "parcel@$domain", brandDomain = domain), "", listOf(text))

    @Test
    fun austrianParcelLabelsHaveAPartnerIdAndACheckDigit() {
        listOf("1019319601540970110305", "1019319601540980110302", "1019319601541040145111").forEach { id ->
            val notice = "Collonummer: $id"
            val url = "https://www.post.at/v2/tnt/sendungsdetails?snr=$id"
            assertEquals(url, read(notice, "post.at")?.url)
            assertEquals(url, read("Österreichische Post $notice", "shop.example")?.url)
            assertNull(read(notice, "apple.com"))
            assertNull(read(notice.dropLast(1) + "0", "post.at"))
        }
        assertNull(read("Sendungsnummer: 1011236513864670170531", "post.at"))
        assertNull(read("Sendungsnummer: 2019319601540970110302", "post.at"))
    }

    @Test
    fun frenchDomesticFormatsNeedLaPosteAndAVerifiedMerchantOrCarrier() {
        listOf("8D00432154789", "CK00879241952", "87000000000000").forEach { id ->
            val notice = "Votre numéro de suivi : $id"
            val url = "https://www.laposte.fr/outils/suivre-vos-envois?code=$id"
            assertEquals(url, read(notice, "laposte.fr")?.url)
            assertEquals(url, read("Colissimo. $notice", "apple.com")?.url)
            assertNull(read("Colissimo. $notice", "shop.example"))
            assertNull(read(notice, "apple.com"))
        }
        assertNull(read("Numéro de suivi : CC000000000FR", "laposte.fr"))
    }

    @Test
    fun finnishParcelFormsAndBelgianBarcodesKeepLeadingZeroes() {
        val post = read("Lähetystunnus: JJFI 000000 12345 123456", "posti.fi")
        assertEquals("JJFI00000012345123456", post?.number)
        assertEquals("https://www.posti.fi/en/tracking", post?.url)
        assertEquals("Posti", read("Tracking: JJFI61647400000811396", "ikea.com")?.carrier)
        assertNull(read("Tracking: JJFI61647400000811396", "shop.example"))
        listOf("323256984521032569", "010541288500452621221234567890").forEach { id ->
            assertEquals(id, read("Numéro de suivi: $id", "bpost.be")?.number)
        }
    }

    @Test
    fun internationalSamplesStillNeedThePostalCheckDigit() {
        assertEquals("Royal Mail", read("Tracking: ZW924750388GB", "royalmail.com")?.carrier)
        assertEquals("Royal Mail", read("Tracking: EC080250821GB", "shop.example")?.carrier)
        assertEquals("Hongkong Post", read("Tracking: ZH363796677HK", "hongkongpost.hk")?.carrier)
        // Some FAQs use 123456789 as a placeholder for the serial and check digit.
        assertNull(read("Sendungsnummer: RY123456789CH", "post.ch"))
        assertNull(read("Numéro de suivi: EE123456789BE", "bpost.be"))
    }
}
