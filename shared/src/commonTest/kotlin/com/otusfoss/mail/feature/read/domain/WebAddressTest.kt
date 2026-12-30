package com.otusfoss.mail.feature.read.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The host a browser opens for an address, by the WHATWG URL rules. */
class WebAddressTest {
    private fun host(address: String): String? = webAddress(address)?.host

    @Test
    fun theHostFollowsTheLastAt() {
        assertEquals("evil.example", host("https://companya.example@evil.example/"))
        assertEquals("evil.example", host("https://companya.example:443@x@evil.example:8443/login"))
        assertEquals("companya.example", host("https://companya.example/@evil.example"))
        assertEquals("companya.example", host("https://companya.example?@evil.example"))
    }

    @Test
    fun backslashesEndTheHostLikeSlashes() {
        assertEquals("evil.example", host("https://evil.example\\@companya.example/"))
        assertEquals("evil.example", host("https:\\\\evil.example\\login"))
        assertEquals("evil.example", host("https:/evil.example"))
        assertEquals("evil.example", host("https:evil.example"))
        assertEquals("evil.example", host("https://///evil.example"))
    }

    @Test
    fun tabsLineBreaksAndOuterSpacesGo() {
        assertEquals("evil.example", host(" \nht\ttps://ev\nil.exa\rmple/ "))
        assertNull(host("https://evil .example/"))
    }

    @Test
    fun caseDotsAndPorts() {
        assertEquals("evil.example", host("HTTPS://EVIL.Example/"))
        assertEquals("evil.example.", host("https://evil.example./"))
        assertEquals("evil.example", host("https://evil.example:8443"))
        assertNull(host("https://evil.example:port/"))
        assertNull(host("https:///"))
        assertNull(host("ftp://evil.example/"))
    }

    @Test
    fun ipAddresses() {
        listOf("192.0.2.7", "3221225991", "0xC0000207", "0300.0.02.7", "192.0.519", "192.0.2.7.").forEach {
            assertEquals("192.0.2.7", host("http://$it/"), it)
        }
        listOf("192.0.2.300", "1.2.3.4.5", "company.1", "09.1", "-1.0.0.1", "+192.0.2.7", "0x-1.1", "0-7.1").forEach {
            assertNull(host("http://$it/"), it)
        }
        assertEquals("[2001:db8::1]", host("https://[2001:DB8::1]:8443/a"))
        assertEquals("[::1]", host("https://user:pw@[::1]/"))
        assertNull(host("https://[::1/"))
    }

    @Test
    fun internationalHostsReadAsPunycode() {
        assertEquals("xn--mnchen-3ya.example", host("https://M\u00DCNCHEN.example/"))
        assertEquals("xn--mnchen-3ya.example", host("https://m%C3%BCnchen.example/"))
        assertEquals("xn--bcher-kva.example", host("https://b\u00FCcher\u3002example/"))
        assertEquals("xn--fiqs8s", host("https://\u4E2D\u56FD/"))
        assertEquals("xn--ls8h.example", host("https://\uD83D\uDCA9.example/"))
        assertEquals("companya.example", host("https://\uFF43ompan\u00ADya\uFF0Eexample/"))
        assertNull(host("https://evil%2Fcompanya.example/"))
        assertNull(host("https://%FF.example/"))
        assertNull(host("https://b\uD83Dcher.example/"))
        assertNull(host("https://evil%00.example/"))
        assertNull(host("https://evil%7F.example/"))
        assertNull(host("https://evil\u0001.example/"))
        assertNull(host("https://${"\u00FC".repeat(100_000)}.example/"))
    }
}
