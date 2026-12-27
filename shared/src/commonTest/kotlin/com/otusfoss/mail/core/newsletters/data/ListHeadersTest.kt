package com.otusfoss.mail.core.newsletters.data

import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.messages.domain.Unsubscribe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ListHeadersTest {
    private val email = EmailObject("e1", receivedAt = "2026-10-04T09:30:00Z")

    @Test
    fun aPostHeaderMarksOnlyAPublicHttpsAddressAsOneClick() {
        val urls = listOf("<ignored>", "mailto:leave@lists.example.org?subject=bye", "https://lists.example.org/u/1")
        val plain = email.copy(listUnsubscribe = urls)
        assertEquals(
            Unsubscribe(web = "https://lists.example.org/u/1", mail = "mailto:leave@lists.example.org?subject=bye"),
            plain.unsubscribe(),
        )
        val oneClick = plain.copy(listUnsubscribePost = " List-Unsubscribe=One-Click ").unsubscribe()
        assertEquals(plain.unsubscribe()?.copy(oneClick = true), oneClick)
        val other = plain.copy(listUnsubscribePost = "List-Unsubscribe=Yes").unsubscribe()
        assertEquals(plain.unsubscribe(), other, "Only the pair of RFC 8058 is ever sent")
        val insecure =
            email
                .copy(
                    listUnsubscribe = listOf("http://lists.example.org/u/1"),
                    listUnsubscribePost = "List-Unsubscribe=One-Click",
                ).unsubscribe()
        assertEquals(Unsubscribe(web = "http://lists.example.org/u/1"), insecure, "Plain http is only opened")
        val local = "https://nas.lan:5001/u/1"
        val inside = email.copy(listUnsubscribe = listOf(local), listUnsubscribePost = "List-Unsubscribe=One-Click")
        assertEquals(Unsubscribe(web = local), inside.unsubscribe(), "A private address is only opened")
        assertNull(email.unsubscribe(), "Mail without the header cannot be left")
    }

    @Test
    fun theAddressesTheMailWasDeliveredToComeAlong() {
        val delivered =
            email.copy(
                listUnsubscribe = listOf("mailto:leave@lists.example.org"),
                deliveredTo = listOf(listOf(EmailAddress(email = "ada@alias.example.org")), null),
                originalTo = listOf(listOf(EmailAddress(email = "ada@alias.example.org"), EmailAddress(email = " "))),
            )
        assertEquals(listOf("ada@alias.example.org"), delivered.unsubscribe()?.deliveredTo)
        val listed = delivered.copy(listId = "\"Weekly\" <weekly.lists.example.org>")
        assertEquals("weekly.lists.example.org", listed.unsubscribe()?.listId)
    }

    @Test
    fun onlyTheTopmostDeliveryHeadersCount() {
        val probed =
            email.copy(
                listUnsubscribe = listOf("mailto:leave@lists.example.org"),
                deliveredTo =
                    listOf(
                        listOf(EmailAddress(email = "ada@alias.example.org")),
                        listOf(EmailAddress(email = "ada@other-alias.example.org")),
                    ),
                originalTo = listOf(null, listOf(EmailAddress(email = "ada@example.org"))),
            )
        assertEquals(listOf("ada@alias.example.org"), probed.unsubscribe()?.deliveredTo)
    }

    @Test
    fun theListIdNamesTheList() {
        assertEquals("Sentry weekly digest", listName("\"Sentry weekly digest\" <weekly.sentry.example>"))
        assertEquals("weekly.sentry.example", listIdentifier("\"Sentry weekly digest\" <weekly.sentry.example>"))
        assertNull(listName("<weekly.sentry.example>"))
        assertNull(listIdentifier("no brackets"))
    }

    @Test
    fun hostileAddressesNeverBecomeAWayOut() {
        val script = email.copy(listUnsubscribe = listOf("javascript:alert(1)", "data:text/html,x", "file:///etc"))
        assertNull(script.unsubscribe())
        val mixed = script.copy(listUnsubscribe = script.listUnsubscribe.orEmpty() + " http://lists.example.org/u ")
        assertEquals(Unsubscribe(web = "http://lists.example.org/u"), mixed.unsubscribe())
    }

    @Test
    fun aQuotedListNameMayHoldAngleBrackets() {
        val header = "\"C++ <vector>\" <daily.lists.example.org>"
        assertEquals("daily.lists.example.org", listIdentifier(header))
        assertEquals("C++ <vector>", listName(header))
    }
}
