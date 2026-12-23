package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.feature.inbox.presentation.feedMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class SearchableMailTest {
    private val mail = SearchableMail(listOf(message("a", "Lake plans"), message("b", "Invoice")))
    private val lake = InboxSearch(query = "lake")
    private val found = FoundMail(lake, setOf("email:b"))

    private fun message(
        id: String,
        subject: String,
    ): MailMessage = feedMessage(id).copy(subject = subject)

    @Test
    fun mailTheServerFoundMatchesEvenWhereTheDeviceCannotSeeWhy() {
        assertEquals(listOf("a"), mail.matching(lake).map { it.id })
        assertEquals(setOf("a", "b"), mail.matching(lake, found = found).map { it.id }.toSet())
    }

    @Test
    fun foundMailStillMeetsTheFiltersAndTheRestOfTheSearch() {
        assertEquals(emptyList(), mail.matching(lake, InboxFilters(status = ReadStatus.Unread), found))
        assertEquals(emptyList(), mail.matching(lake.copy(senders = setOf("bo@example.org")), found = found))
    }

    @Test
    fun anAnswerHoldsWhileItsLastWordGrowsOrShrinksOnly() {
        assertTrue(found.appliesTo(lake.copy(query = " lake")))
        assertTrue(found.appliesTo(lake.copy(query = "lake pl")))
        assertTrue(found.appliesTo(lake.copy(query = "lak")))
        assertFalse(found.appliesTo(lake.copy(query = "plans")))
        assertFalse(found.appliesTo(lake.copy(field = SearchField.Subject)))
    }

    @Test
    fun askingTheSameAgainKeepsTheAnswer() {
        assertSame(mail.matching(lake), mail.matching(lake.copy()))
    }
}
