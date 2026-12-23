package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.SearchField
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class SearchConditionsTest {
    private fun conditions(
        search: InboxSearch,
        zone: TimeZone = TimeZone.UTC,
    ) = search.conditions(zone).map { it.toJson().toString() }

    @Test
    fun eachWordLooksInTheChosenField() {
        assertEquals(listOf("""{"text":"lake"}""", """{"text":"plans"}"""), conditions(InboxSearch(" lake  plans ")))
        assertEquals(
            listOf("""{"subject":"lake"}"""),
            conditions(InboxSearch("lake", field = SearchField.Subject)),
        )
        assertEquals(listOf("""{"body":"lake"}"""), conditions(InboxSearch("lake", field = SearchField.Body)))
        assertEquals(emptyList(), conditions(InboxSearch("  ")))
    }

    @Test
    fun sendersFilesAndWholeLocalDaysNarrowTheSearch() {
        val search =
            InboxSearch(
                senders = setOf("ada@example.org"),
                withFiles = true,
                dateStart = "2026-10-01",
                dateEnd = "2026-10-03",
            )
        assertEquals(
            listOf(
                """{"from":"ada@example.org"}""",
                """{"hasAttachment":true}""",
                """{"after":"2026-09-30T22:00:00Z"}""",
                """{"before":"2026-10-03T22:00:00Z"}""",
            ),
            conditions(search, TimeZone.of("Europe/Zurich")),
        )
    }
}
