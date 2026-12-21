package com.otusfoss.mail.core.remoteimages.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class ImageAddressTest {
    @Test
    fun acceptsPublicHttpsAddressesInOnePlainForm() {
        val accepted =
            mapOf(
                "https://img.example.com/a.png" to "https://img.example.com/a.png",
                "HTTPS://IMG.Example.COM/a.png?x=1&y=2#top" to "https://img.example.com/a.png?x=1&y=2",
                "https://img.example.com:443/a.png" to "https://img.example.com/a.png",
                "https://img.example.com" to "https://img.example.com/",
                "https://img.example.com?x=1" to "https://img.example.com/?x=1",
                "https://xn--bcher-kva.example/x.png" to "https://xn--bcher-kva.example/x.png",
                "https://shop.xn--p1ai/x.png" to "https://shop.xn--p1ai/x.png",
                "https://cdn_1.mail.example.co.uk/t/x.gif" to "https://cdn_1.mail.example.co.uk/t/x.gif",
                "https://img.example.com/ü.png" to "https://img.example.com/%C3%BC.png",
            )
        accepted.forEach { (raw, text) -> assertEquals(text, ImageAddress.parse(raw)?.text, raw) }
    }

    @Test
    fun encodesByUtf8BytesAndKeepsOnlyCharactersAPathOrQueryMayHold() {
        val encoded =
            mapOf(
                "https://img.example.com/😀.png" to "/%F0%9F%98%80.png",
                "https://img.example.com/a\"b<c>d^e`f{g|h}i[j].png" to "/a%22b%3Cc%3Ed%5Ee%60f%7Bg%7Ch%7Di%5Bj%5D.png",
                "https://img.example.com/100%.png?q=50%&ok=%2F" to "/100%25.png?q=50%25&ok=%2F",
                "https://img.example.com/a.png?x=ü&y='z'" to "/a.png?x=%C3%BC&y='z'",
                "https://img.example.com/s;p=1/~a!*(),$+@:.png" to "/s;p=1/~a!*(),$+@:.png",
            )
        encoded.forEach { (raw, target) -> assertEquals(target, ImageAddress.parse(raw)?.target, raw) }
        val longest = "https://img.example.com/" + "a".repeat(MAX_ADDRESS_CHARS - 30)
        assertNull(ImageAddress.parse(longest + "😀😀"))
    }

    @Test
    fun removesDotSegments() {
        mapOf(
            "https://img.example.com/a/b/../c.png" to "/a/c.png",
            "https://img.example.com/a/./b/./c.png" to "/a/b/c.png",
            "https://img.example.com/../../etc/passwd" to "/etc/passwd",
            "https://img.example.com/a/%2e%2E/b.png" to "/b.png",
            "https://img.example.com/a/b/.." to "/a/",
            "https://img.example.com/a/.." to "/",
            "https://img.example.com/a/b/..?x=../y" to "/a/?x=../y",
            "https://img.example.com/a..b/.c" to "/a..b/.c",
        ).forEach { (raw, target) -> assertEquals(target, ImageAddress.parse(raw)?.target, raw) }
    }

    @Test
    fun refusesOtherSchemesPortsAndUserNames() {
        listOf(
            "http://img.example.com/a.png",
            "ftp://img.example.com/a.png",
            "file:///etc/passwd",
            "data:image/png;base64,AAAA",
            "javascript:alert(1)",
            "https:img.example.com/a.png",
            "https:/img.example.com/a.png",
            "https://img.example.com:8443/a.png",
            "https://img.example.com:0443/a.png",
            "https://img.example.com:80/a.png",
            "https://img.example.com:/a.png",
            "https://img.example.com:443:443/a.png",
            "https://user@img.example.com/a.png",
            "https://user:secret@img.example.com/a.png",
            "https://img.example.com@evil.example.com/a.png",
            "https://img.example.com\\@evil.example.com/",
            "https://img.example.com/a\\b.png",
        ).forEach { assertNull(ImageAddress.parse(it), it) }
    }

    @Test
    fun refusesIpLiteralsInEveryForm() {
        listOf(
            "https://127.0.0.1/a.png",
            "https://10.0.0.1/a.png",
            "https://169.254.169.254/latest/meta-data/",
            "https://127.1/a.png",
            "https://2130706433/a.png",
            "https://0x7f000001/a.png",
            "https://0x7F.0.0.1/a.png",
            "https://0x7f.0x0.0x0.0x1/a.png",
            "https://017700000001/a.png",
            "https://0177.0.0.01/a.png",
            "https://1.2.3.4.5/a.png",
            "https://[::1]/a.png",
            "https://[::ffff:127.0.0.1]/a.png",
            "https://[fe80::1%25eth0]/a.png",
            "https://::1/a.png",
        ).forEach { assertNull(ImageAddress.parse(it), it) }
    }

    @Test
    fun refusesLocalAndMalformedHostNames() {
        listOf(
            "https://localhost/a.png",
            "https://LOCALHOST/a.png",
            "https://localhost./a.png",
            "https://img.localhost/a.png",
            "https://printer.local/a.png",
            "https://db.internal/a.png",
            "https://router.home.arpa/a.png",
            "https://1.0.0.127.in-addr.arpa/a.png",
            "https://nas.lan/a.png",
            "https://intranet/a.png",
            "https://img.example.com./a.png",
            "https://img..example.com/a.png",
            "https://-img.example.com/a.png",
            "https://img.exa%6dple.com/a.png",
            "https://bücher.example/a.png",
            "https:///a.png",
            "https://",
            "https://${"a".repeat(64)}.example.com/a.png",
        ).forEach { assertNull(ImageAddress.parse(it), it) }
    }

    @Test
    fun refusesSpacesControlsAndOverlongAddresses() {
        listOf(
            "https://img.example.com/a b.png",
            " https://img.example.com/a.png",
            "https://img.exa\tmple.com/a.png",
            "https://img.example.com/a\n.png",
            "https://img.example.com/a\u007F.png",
            "https://img.example.com/" + "a".repeat(MAX_ADDRESS_CHARS),
        ).forEach { assertNull(ImageAddress.parse(it), it) }
        val longest = "https://img.example.com/" + "a".repeat(MAX_ADDRESS_CHARS - "https://img.example.com/".length)
        assertEquals(longest, ImageAddress.parse(longest)?.text)
    }

    @Test
    fun resolvesRelativeRedirectsOnTheSameHost() {
        val from = ImageAddress.parse("https://img.example.com/news/a.png?id=1") ?: error("parsed")
        mapOf(
            "/b.png" to "https://img.example.com/b.png",
            "b.png" to "https://img.example.com/news/b.png",
            "?id=2" to "https://img.example.com/news/a.png?id=2",
            "//cdn.example.net/c.png" to "https://cdn.example.net/c.png",
            "https://cdn.example.net:443/c.png" to "https://cdn.example.net/c.png",
            "  /padded.png " to "https://img.example.com/padded.png",
            "../up.png" to "https://img.example.com/up.png",
            "../../../../x/./y.png" to "https://img.example.com/x/y.png",
            "./😀.png" to "https://img.example.com/news/%F0%9F%98%80.png",
        ).forEach { (location, text) -> assertEquals(text, from.redirect(location)?.text, location) }
        assertSame(from, from.redirect("#part"))
    }

    @Test
    fun refusesRedirectsThatBreakARule() {
        val from = ImageAddress.parse("https://img.example.com/a.png") ?: error("parsed")
        listOf(
            "",
            "http://img.example.com/a.png",
            "https://img.example.com:8443/a.png",
            "https://127.0.0.1/a.png",
            "//localhost/a.png",
            "//[::1]/a.png",
            "/\\evil.example.com/a.png",
            "javascript:alert(1)",
            "https://user@img.example.com/a.png",
        ).forEach { assertNull(from.redirect(it), it) }
    }
}
