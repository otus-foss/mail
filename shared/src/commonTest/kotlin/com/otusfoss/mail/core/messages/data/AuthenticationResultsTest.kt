package com.otusfoss.mail.core.messages.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.decoded
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthenticationResultsTest {
    private val server = "mx.example.net; dkim=pass header.d=shop.com; spf=pass smtp.mailfrom=shop.com"
    private val site = "example.net"

    private fun passOf(vararg fields: String) = dmarcPassDomain(fields.toList(), "news@shop.com", site)

    @Test
    fun aDmarcPassForTheFromDomainFromTheUsersServerCounts() {
        assertEquals("shop.com", passOf("$server; dmarc=pass (p=REJECT) header.from=Shop.com policy.dmarc=reject"))
        assertEquals("shop.com", passOf("mail.example.net 1; dmarc=pass header.from=shop.com"))
    }

    @Test
    fun aFieldFromAnotherServerDoesNotCount() {
        assertNull(passOf("evil.example; dmarc=pass header.from=shop.com"))
        assertNull(passOf("example.net.evil.com; dmarc=pass header.from=shop.com"))
        assertNull(dmarcPassDomain(listOf("$server; dmarc=pass header.from=shop.com"), "news@shop.com", ""))
    }

    @Test
    fun aServerUnderAMultiLabelSuffixTrustsOnlyItsOwnDomain() {
        fun bankPass(id: String) =
            dmarcPassDomain(listOf("$id; dmarc=pass header.from=bank.co.uk"), "news@bank.co.uk", "example.co.uk")
        assertEquals("bank.co.uk", bankPass("mx.example.co.uk"))
        assertEquals("bank.co.uk", bankPass("example.co.uk"))
        assertNull(bankPass("evil.co.uk"))
        assertNull(bankPass("co.uk"))
    }

    @Test
    fun aServerWithoutADomainTrustsOnlyItsExactHost() {
        fun pass(id: String) =
            dmarcPassDomain(listOf("$id; dmarc=pass header.from=shop.com"), "a@shop.com", "192.0.2.7")
        assertEquals("shop.com", pass("192.0.2.7"))
        assertNull(pass("2.7"))
    }

    @Test
    fun anEmailNamesItsSendersDomainOnlyWhenTheServerVerifiedIt() {
        val email =
            EmailObject(
                id = "e1",
                receivedAt = "2026-10-04T09:30:00Z",
                from = listOf(EmailAddress(email = " News@Shop.com ")),
                authenticationResults = listOf("$server; dmarc=pass header.from=shop.com"),
            )

        assertEquals("shop.com", email.verifiedDomain(site))
        assertNull(email.verifiedDomain(""))
        assertNull(email.copy(from = null).verifiedDomain(site))
        assertNull(email.copy(authenticationResults = null).verifiedDomain(site))
        assertNull(email.copy(from = listOf(EmailAddress(email = "news@ shop.com"))).verifiedDomain(site))
    }

    @Test
    fun onlyTheTopmostFieldCounts() {
        val forged = "mx.example.net; dmarc=pass header.from=shop.com"
        assertNull(passOf("$server; dmarc=fail header.from=shop.com", forged))
        assertNull(passOf(server, forged))
    }

    @Test
    fun aPassForAnotherDomainOrAnyFailDoesNotCount() {
        assertNull(passOf("$server; dmarc=pass header.from=other.com"))
        assertNull(passOf("$server; dmarc=pass header.from=shop.com; dmarc=fail header.from=shop.com"))
    }

    @Test
    fun onlyAFailForTheFromDomainByTheUsersServerIsAFail() {
        fun fails(field: String?) = dmarcFails(listOfNotNull(field), "news@shop.com", site)
        assertTrue(fails("$server; dmarc=fail (p=reject) header.from=Shop.com"))
        assertFalse(fails(null))
        for (result in listOf("pass", "none", "temperror", "permerror")) {
            assertFalse(fails("$server; dmarc=$result header.from=shop.com"), result)
        }
        assertFalse(fails("$server; dmarc=fail header.from=other.com"))
        assertFalse(fails("evil.example; dmarc=fail header.from=shop.com"))
    }

    @Test
    fun resultsInsideQuotedStringsOrCommentsDoNotCount() {
        assertNull(passOf("mx.example.net; spf=pass smtp.mailfrom=\"a; dmarc=pass header.from=shop.com; b\"@evil.com"))
        assertNull(passOf("mx.example.net; spf=pass (x; dmarc=pass header.from=shop.com) smtp.mailfrom=evil.com"))
        assertNull(passOf("mx.example.net; dmarc=pass header.from=evil.com reason=\"x header.from=shop.com y\""))
    }

    @Test
    fun aFoldedRawFieldStillCounts() {
        val field = " mail.example.org;\r\n\tspf=pass smtp.mailfrom=a@shop.com;\r\n\tdmarc=pass header.from=shop.com"
        assertEquals("shop.com", dmarcPassDomain(listOf(field), "news@shop.com", "example.org"))
    }

    @Test
    fun aResultInsideABalancedQuotedStringDoesNotCount() {
        assertNull(passOf("mx.example.net; spf=pass reason=\"x; dmarc=pass header.from=shop.com\""))
    }

    @Test
    fun anUnclosedQuoteCountsAsNoPass() {
        val field =
            "mx.example.net; spf=pass smtp.helo=x; dmarc=pass header.from=shop.com; " +
                "y=\"; dmarc=fail header.from=shop.com"
        assertNull(passOf(field))
    }

    @Test
    fun anUnclosedCommentCountsAsNoPass() {
        assertNull(passOf("$server; dmarc=pass header.from=shop.com (x; dmarc=fail header.from=shop.com"))
    }

    @Test
    fun anEmailCachedWithTheTextFormDecodesUnverified() {
        val json =
            """{"id":"e1","receivedAt":"2026-11-01T00:00:00Z",""" +
                """"header:Authentication-Results:asText:all":["mx.example.net; dmarc=pass header.from=shop.com"]}"""
        val email = mapOf("e1" to json).decoded(EmailObject.serializer()).getValue("e1")
        assertNull(email.authenticationResults)
    }
}
