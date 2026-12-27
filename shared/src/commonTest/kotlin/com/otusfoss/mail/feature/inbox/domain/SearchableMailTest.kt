package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.QuickFacet
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.feature.inbox.presentation.feedMessage
import kotlinx.datetime.LocalDateTime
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
    fun upcomingRemindersComeFirstAndSoonestFirstWhateverTheSort() {
        val rows = listOf(message("a", "Lake"), upcoming("late", day = 9), upcoming("soon", day = 2))
        val sorts = FilterSort.entries.map { InboxFilters(sort = it) }
        sorts.forEach { filters ->
            assertEquals(
                listOf("soon", "late", "a"),
                SearchableMail(rows).matching(InboxSearch(), filters).map { it.id },
            )
        }
    }

    private fun upcoming(
        id: String,
        day: Int,
    ) = message(id, "Lake").copy(placedBy = RowPlacement(LocalDateTime(2030, 1, day, 9, 0), upcoming = true))

    @Test
    fun askingTheSameAgainKeepsTheAnswer() {
        assertSame(mail.matching(lake), mail.matching(lake.copy()))
    }

    @Test
    fun aTurkishIMatchesEitherCase() {
        val turkish = SearchableMail(listOf(message("a", "İstanbul"), message("b", "IŞIK")))
        assertEquals(listOf("a"), turkish.matching(InboxSearch(query = "istanbul")).map { it.id })
        assertEquals(listOf("b"), turkish.matching(InboxSearch(query = "ışık")).map { it.id })
    }

    @Test
    fun aPickedSenderMatchesHoweverTheAddressIsCased() {
        val sent = message("a", "Lake").let { it.copy(sender = it.sender.copy(address = "grace@EXAMPLE.ORG")) }
        val grace = InboxSearch(senders = setOf("grace@example.org"))
        assertEquals(listOf("a"), SearchableMail(listOf(sent)).matching(grace).map { it.id })
    }

    @Test
    fun aRowWithAPaperclipAndNoFileNameCountsAsHavingFiles() {
        val draft = message("a", "Lake").copy(attributes = MailAttributes(hasAttachment = true))
        val rows = SearchableMail(listOf(draft))
        val filtered = rows.matching(InboxSearch(), InboxFilters(quick = setOf(QuickFacet.Attachments)))
        assertEquals(listOf("a"), filtered.map { it.id })
        assertEquals(listOf("a"), rows.matching(InboxSearch(withFiles = true)).map { it.id })
    }
}
