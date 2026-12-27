package com.otusfoss.mail.feature.read.domain

import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** When a link's text names another site than the link opens, and which part of an address is the site. */
class LinkCheckTest {
    private val endings = "com\nnet\nuk\nco.uk\nde\nio\ngithub.io\nmd\nzip\nrs"
    private val check = LinkCheck(PublicSuffixDomainResolver { endings }::site)
    private val stranger = MailSender("Support", "support@signin24.example")

    private suspend fun claim(
        text: String,
        url: String = "https://evil.example/",
        sender: MailSender = stranger,
    ): String? = check.report(url, text, sender).claims?.text

    private suspend fun site(url: String): String? {
        val opens = check.report(url, "Click here", stranger).opens
        return opens.site?.let(opens.text::substring)
    }

    @Test
    fun anotherSiteInTheTextIsAClaim() =
        runTest {
            val report =
                check.report(
                    "https://companya.example.signin24.example/login?user=alex",
                    "companya.example/login",
                    stranger,
                )
            assertEquals(ShownAddress("companya.example/login", 0..15), report.claims)
            assertEquals("signin24.example", report.opens.site?.let(report.opens.text::substring))
        }

    @Test
    fun theSameSiteIsNone() =
        runTest {
            assertNull(claim("companya.example/login", "https://docs.companya.example/x"))
            assertNull(claim("https://www.companya.example", "http://COMPANYA.example.:8080/"))
            assertNull(claim("shop.company.co.uk", "https://company.co.uk/"))
            assertNull(claim("m\u00FCnchen.de", "https://xn--mnchen-3ya.de/"))
            assertNull(claim("http://192.0.2.7/a", "http://192.0.2.7/b"))
            assertNull(claim("https://companya.example@evil.example/"))
        }

    @Test
    fun anAccentWrittenAsItsOwnCharacterNamesTheSameSite() =
        runTest {
            assertNull(claim("mu\u0308nchen.de", "https://xn--mnchen-3ya.de/"))
        }

    @Test
    fun sitesThatShareOnlyAPublicSuffixDiffer() =
        runTest {
            assertNotNull(claim("companya.co.uk", "https://evil.co.uk/"))
            assertNotNull(claim("companya.github.io", "https://evil.github.io/"))
            assertNotNull(claim("http://192.0.2.7/", "http://198.51.100.7/"))
            assertNotNull(claim("companya.example", "https://companya.example@evil.example/"))
            assertNotNull(claim("companya.example", "https://[2001:db8::1]/"))
        }

    @Test
    fun addressesAreFoundInTheirDisguises() =
        runTest {
            listOf(
                "companya.example",
                "www.companya.example",
                "HTTPS://CompanyA.example/",
                "companya.example:443",
                "companya.example?a=1",
                "https:\\\\companya.example",
                "companya.example/@user",
                "192.0.2.7/login",
            ).forEach { assertEquals(it, claim(it)) }
            listOf(
                " \u00A0companya.example\n",
                "com\u200Bpanya\u00AD.exa\uFEFFmple\u2060",
                "\u202Acompanya.example\u202C",
                "\"companya.example\"",
                "\u00ABcompanya.example\u00BB",
                "<companya.example>",
                "(companya.example).",
                "[companya.example]",
                "\u2192 companya.example",
                "companya\uDB40\uDC61.example\u3164",
            ).forEach { assertEquals("companya.example", claim(it), it) }
            assertEquals("companya\uFF0Eexample", claim("companya\uFF0Eexample"))
        }

    @Test
    fun otherTextIsNoAddress() =
        runTest {
            listOf(
                "",
                "Click here",
                "Go to companya.example",
                "3.5",
                "v2.0",
                "1.2.3.4",
                "12.10.2026",
                "24/7",
                "and/or",
                "Node.js",
                "Node.js/Express",
                "README.md",
                "report.zip",
                "main.rs",
                "notes.txt",
                "alex@companya.example",
                "mailto:alex@companya.example",
                "wait...what",
                "localhost",
            ).forEach { assertNull(claim(it), it) }
        }

    @Test
    fun aFileEndingCountsOnceTheTextIsClearlyAnAddress() =
        runTest {
            listOf("https://readme.md", "www.readme.md", "readme.md/login").forEach { assertNotNull(claim(it), it) }
        }

    @Test
    fun anotherSiteBesideOtherWordsIsNotOpenedUnasked() =
        runTest {
            suspend fun mixed(text: String) = check.report("https://evil.example/", text, stranger).mixed
            assertTrue(mixed("Click https://companya.example/signin"))
            assertTrue(mixed("Sign in at www.companya.example\u00A0now."))
            assertFalse(mixed("Read more"))
            assertFalse(mixed("Version 1.2 of README.md"))
            assertFalse(mixed("Visit evil.example today, or write to alex@companya.example"))
            assertFalse(mixed("www.companya.example"))
        }

    @Test
    fun aConfirmedSenderMayNameTheirOwnSite() =
        runTest {
            val url = "https://click.mail-stats.example/r/8842?to=prints"
            val shop = MailSender("Studio B", "hi@news.studio-b.example", brandDomain = "news.studio-b.example")
            assertNull(claim("studio-b.example/prints", url, shop))
            assertNotNull(claim("studio-b.example/prints", url, shop.copy(brandDomain = null)))
            assertNotNull(claim("studio-b.example/prints", url, shop.copy(address = "hi@evil.example")))
            assertNotNull(claim("companya.example", url, shop))
        }

    @Test
    fun anAddressAtASharedMailProviderDoesNotMakeItsSiteTheSendersOwn() =
        runTest {
            val url = "https://evil.example/"

            fun at(domain: String) = MailSender("Alex", "alex@$domain", brandDomain = domain)
            assertNotNull(claim("gmail.com", url, at("gmail.com")))
            assertNotNull(claim("https://account.proton.me/login", url, at("proton.me")))
            assertNotNull(claim("login.yahoo.co.uk", url, at("yahoo.co.uk")))
            assertNotNull(claim("www.fastmail.com", url, at("alex.fastmail.com")))
            assertNotNull(claim("WEB.de", url, at("Web.de")))
            assertNull(claim("login.yahoo.co.uk", "https://mail.yahoo.co.uk/", at("yahoo.co.uk")))
            assertNull(claim("notgmail.com", url, at("notgmail.com")))
            assertNull(claim("gmail.com.example", url, at("gmail.com.example")))
        }

    @Test
    fun theSiteIsTheRegistrableDomainOfTheRealHost() =
        runTest {
            assertEquals("companya.example", site("https://docs.companya.example/brief/q4"))
            assertEquals("evil.co.uk", site("https://companya.example@a.evil.co.uk:8443/companya.example"))
            assertEquals("EVIL.example", site("https://www.EVIL.example./"))
            assertEquals("evil.example", site("https://evil.example.evil.example/"))
            assertEquals("192.0.2.7", site("http://192.0.2.7/a"))
            assertEquals("[::1]", site("http://[::1]:80/"))
            assertEquals("localhost", site("http://localhost/"))
            assertNull(site("https://exa mple/"))
        }
}
