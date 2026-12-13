package com.otusfoss.mail.feature.folders.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SortConditionsTest {
    @Test
    fun aMessageOffersItsSenderDomainRecipientAndSubjectWord() {
        assertEquals(
            listOf(
                SortCondition(
                    SortBy.Sender,
                    "billing@acme.example",
                    RuleCondition.Address(AddressField.From, AddressMatch.Exact("billing@acme.example")),
                ),
                SortCondition(
                    SortBy.Domain,
                    "@acme.example",
                    RuleCondition.Address(AddressField.From, AddressMatch.Domain("acme.example")),
                ),
                SortCondition(
                    SortBy.Recipient,
                    "me@home.example",
                    RuleCondition.Address(AddressField.To, AddressMatch.Exact("me@home.example")),
                ),
                SortCondition(
                    SortBy.Subject,
                    "Invoice",
                    RuleCondition.Text(TextField.Subject, TextOperator.Contains, "Invoice"),
                ),
            ),
            sortConditions("billing@acme.example", "me@home.example", "Your Invoice #1042"),
        )
    }

    @Test
    fun partsTheMessageLacksAreLeftOut() {
        assertEquals(
            listOf(SortBy.Sender),
            sortConditions("postmaster", recipient = " ", subject = "Hi").map { it.kind },
        )
        assertEquals(emptyList(), sortConditions("", "", ""))
    }

    @Test
    fun theKeywordIsTheFirstLongUncommonWordWithoutPunctuation() {
        assertEquals("order", subjectKeyword("Re: Fwd: your order has shipped!"))
        assertEquals("Rechnung", subjectKeyword("„Rechnung“ für Oktober"))
        assertNull(subjectKeyword("Re: this is just for you"))
        assertNull(subjectKeyword("A1B2 2026"))
    }

    @Test
    fun anUnusableAddressOffersNoSenderDomainOrRecipientRule() {
        val conditions = sortConditions("ada@corp\\u{200E}.example.com", "me\\u{007F}@home.example", "Invoice due")

        assertEquals(listOf(SortBy.Subject), conditions.map { it.kind })
    }

    @Test
    fun textTheServerWouldExpandOffersNoRule() {
        val hostile = sortConditions("boss\${1}@corp.example", "me@\${hex:68}ome.example", "Invoice due")
        assertEquals(listOf(SortBy.Domain, SortBy.Subject), hostile.map { it.kind })
        assertEquals("@corp.example", hostile.first().value, "The domain is matched as it is shown")
        val encoded = sortConditions("\${hex:62}oss@\${hex:63}orp.example", "", "")
        assertEquals(emptyList(), encoded)
    }
}
