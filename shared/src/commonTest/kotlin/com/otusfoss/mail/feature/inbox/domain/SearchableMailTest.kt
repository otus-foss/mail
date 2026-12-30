package com.otusfoss.mail.feature.inbox.domain

import com.otusfoss.mail.core.messages.domain.FilterSort
import com.otusfoss.mail.core.messages.domain.MailConversation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReadStatus
import com.otusfoss.mail.core.messages.domain.RowPlacement
import com.otusfoss.mail.core.messages.domain.ThreadEmail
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
    fun wordsMatchWithoutTheirAccents() {
        val accented = SearchableMail(listOf(message("a", "Einladung nach Zürich"), message("b", "Zurich office")))
        assertEquals(setOf("a", "b"), accented.matching(InboxSearch("zurich")).map { it.id }.toSet())
        assertEquals(setOf("a", "b"), accented.matching(InboxSearch("Zürich")).map { it.id }.toSet())
    }

    @Test
    fun aQuotedPhraseMatchesOnlyItsWordsTogether() {
        val rows = SearchableMail(listOf(message("a", "Rent for May"), message("b", "May I ask for the rent")))
        assertEquals(setOf("a", "b"), rows.matching(InboxSearch("for may")).map { it.id }.toSet())
        assertEquals(listOf("a"), rows.matching(InboxSearch("\"for may\"")).map { it.id })
        assertEquals(listOf("a"), rows.matching(InboxSearch("\"for ma")).map { it.id }, "While it is typed")
    }

    @Test
    fun recipientsAndFileNamesMatchAnywhereOnly() {
        val sent =
            message("a", "Lease").let {
                it.copy(
                    attributes = it.attributes.copy(attachments = listOf("floorplan.pdf")),
                    conversation =
                        MailConversation(
                            "t",
                            messageCount = 1,
                            senders = listOf(it.sender),
                            answered = false,
                            members = emptyList(),
                            last =
                                ThreadEmail(
                                    it.sender,
                                    listOf(MailSender("Nora Weiss", "nora@example.org")),
                                    it.received,
                                ),
                        ),
                )
            }
        val rows = SearchableMail(listOf(sent))
        listOf("weiss", "nora@example", "floorplan").forEach { term ->
            assertEquals(listOf("a"), rows.matching(InboxSearch(term)).map { it.id }, term)
            assertEquals(emptyList(), rows.matching(InboxSearch(term, field = SearchField.Subject)), term)
        }
    }

    @Test
    fun anAnswerHoldsWhileAPhraseIsTyped() {
        val typed = FoundMail(InboxSearch("\"lake pl"), setOf("email:b"))
        assertTrue(typed.appliesTo(InboxSearch("\"lake plans\"")))
    }
}
