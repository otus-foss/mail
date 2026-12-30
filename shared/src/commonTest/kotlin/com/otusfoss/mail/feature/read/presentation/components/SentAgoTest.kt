package com.otusfoss.mail.feature.read.presentation.components

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlin.test.Test
import kotlin.test.assertEquals

class SentAgoTest {
    @Test
    fun readyMadeWaitsReadAsWeeksAndOthersAsDays() {
        val today = LocalDate(2026, 11, 6)
        val labels = listOf(0, 1, 3, 7, 14, 30).map { sentAgo(today.minus(DatePeriod(days = it)), today) }
        assertEquals(
            listOf(
                "Sent today",
                "Sent yesterday",
                "Sent 3 days ago",
                "Sent a week ago",
                "Sent two weeks ago",
                "Sent 30 days ago",
            ),
            labels,
        )
    }
}
