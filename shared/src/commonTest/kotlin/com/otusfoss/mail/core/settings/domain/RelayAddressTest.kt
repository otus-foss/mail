package com.otusfoss.mail.core.settings.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RelayAddressTest {
    @Test
    fun anHttpsOriginIsKeptWithoutItsDefaultPort() {
        assertEquals(RelayAddress("relay.example.org"), parseRelayUrl("https://relay.example.org"))
        assertEquals("https://relay.example.org", parseRelayUrl("https://relay.example.org:443/")?.url)
        assertEquals("https://relay.example.org", parseRelayUrl("  HTTPS://Relay.Example.ORG/  ")?.url)
    }

    @Test
    fun aBareHostMeansHttps() {
        assertEquals("https://relay.example.org", parseRelayUrl("relay.example.org")?.url)
        assertEquals(RelayAddress("relay.example.org", 8443), parseRelayUrl("relay.example.org:8443"))
        assertEquals("https://relay.example.org:8443", parseRelayUrl("relay.example.org:8443")?.url)
        assertEquals(RelayAddress("10.0.0.7", 8443), parseRelayUrl("https://10.0.0.7:8443"))
    }

    @Test
    fun plainHttpAndOtherSchemesAreRefused() {
        listOf(
            "http://relay.example.org",
            "HTTP://relay.example.org",
            "ftp://relay.example.org",
            "http:relay.example.org",
        ).forEach { assertNull(parseRelayUrl(it), it) }
    }

    @Test
    fun anythingBesideTheOriginIsRefused() {
        listOf(
            "https://relay.example.org/path",
            "https://relay.example.org/?token=1",
            "https://relay.example.org?token=1",
            "https://relay.example.org#top",
            "https://user@relay.example.org",
            "https://user:secret@relay.example.org",
            "https://relay.example.org//",
            "https://relay.example.org/%2e",
            "https://[::1]:8443",
        ).forEach { assertNull(parseRelayUrl(it), it) }
    }

    @Test
    fun whatIsNoHostOrPortIsRefused() {
        listOf(
            "",
            "   ",
            "https://",
            "https://:8443",
            "relay..example.org",
            "relay.example.org.",
            "-relay.example.org",
            "relay-.example.org",
            "relay example.org",
            "relay_1.example.org",
            "relay.example.org:",
            "relay.example.org:0",
            "relay.example.org:65536",
            "relay.example.org:123456",
            "relay.example.org:44a",
            "relay.example.org:8443:1",
            "${"a".repeat(64)}.example.org",
            List(64) { "abc" }.joinToString("."),
        ).forEach { assertNull(parseRelayUrl(it), it) }
    }

    @Test
    fun aNameInAnotherScriptIsKeptAsItsAsciiForm() {
        assertEquals("https://xn--bcher-kva.example", parseRelayUrl("https://Bücher.example")?.url)
        assertEquals("https://xn--mnchen-3ya.de:8443", parseRelayUrl("münchen.de:8443")?.url)
        assertEquals("https://xn--r8jz45g.xn--zckzah", parseRelayUrl("例え.テスト")?.url)
        // U+10330, beyond the basic plane, sits in one surrogate pair.
        assertEquals("xn--ab-ng6n.example", parseRelayUrl("a\uD800\uDF30b.example")?.host)
        assertEquals("xn--e1afmkfd.example", parseRelayUrl("пример.example")?.host)
        assertEquals("https://xn--relay-example.org", parseRelayUrl("xn--relay-example.org")?.url)
    }

    @Test
    fun aNameEndingInANumberIsOnlyADottedIpv4Address() {
        assertEquals(RelayAddress("192.168.1.20"), parseRelayUrl("192.168.1.20"))
        assertEquals(RelayAddress("0.0.0.0"), parseRelayUrl("0.0.0.0"))
        listOf(
            "1234",
            "1.2.3",
            "1.2.3.4.5",
            "256.1.1.1",
            "1.2.3.0255",
            "01.2.3.4",
            "relay.123",
            "a.b.c.4",
            "2130706433",
        ).forEach { assertNull(parseRelayUrl(it), it) }
        // A number before the last label is an ordinary name.
        assertEquals("https://123.example.org", parseRelayUrl("123.example.org")?.url)
    }

    @Test
    fun whatIsTooLongIsRefusedBeforeItIsWorkedOn() {
        assertNull(parseRelayUrl("a".repeat(301)))
        assertNull(parseRelayUrl("${"é".repeat(60)}.example"))
        assertNull(parseRelayUrl("${"\uD800\uDF30".repeat(32)}.example"))
        assertNull(parseRelayUrl("é".repeat(100_000)))
        // The longest label of high code points that is still tried gives a delta no Int overflows on.
        val high = parseRelayUrl("${"\uD87E\uDC00".repeat(29)}.example")
        assertEquals("xn--hz2naaaaaaaaaaaaaaaaaaaaaaaaaaaa.example", high?.host)
        val long = "a.".repeat(120) + "example"
        assertEquals("https://$long", parseRelayUrl(long)?.url)
    }

    @Test
    fun brokenAndUnassignedCharactersAreRefused() {
        listOf(
            "rel\uD800ay.example",
            "rel\uDF30ay.example",
            "relay\uD800.example",
            "\uDB40\uDC01relay.example",
            "\uDBFF\uDFFDrelay.example",
            "\uD83F\uDFFFrelay.example",
            "\uD900\uDC00relay.example",
            "rel\u200Bay.example",
            "rel\uE000ay.example",
        ).forEach { assertNull(parseRelayUrl(it), it.map { char -> char.code.toString(16) }.toString()) }
    }

    @Test
    fun theOtusRelayIsAnAddress() {
        assertEquals(RelayAddress("relay.otusfoss.com", 443), parseRelayUrl(OTUS_RELAY_URL))
    }
}
