package com.otusfoss.mail.feature.compose.presentation.components

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.actionbar.components.BarToken
import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class SendContextTest {
    private val grace = MailSender("Grace Hopper", "grace@example.org")
    private val alan = MailSender("Alan Turing", "alan@example.org")
    private val at = LocalDateTime(2026, 10, 14, 8, 0)
    private val dates = DateFormatter(DateFormatPreference.DayMonthYearDots)

    @Test
    fun aMailToOnePersonNamesThem() {
        val context = assertNotNull(sendContext(listOf(grace), at = null, dates))
        assertIs<BarToken.Person>(context.token)
        assertEquals("Grace", context.subtitle)
        assertEquals("to Grace Hopper", context.description)
    }

    @Test
    fun aMailForLaterShowsItsDayAndTimeWithThePeople() {
        val context = assertNotNull(sendContext(listOf(grace, alan), at, dates))
        val date = assertIs<BarToken.Date>(context.token)
        assertEquals("Oct" to "14", date.month to date.day)
        assertEquals("8:00, 2 people", context.subtitle)
        assertEquals("Wednesday, 14 October 2026, 8:00, to 2 people", context.description)
    }

    @Test
    fun aMailForLaterToOnePersonNamesThem() =
        assertEquals("8:00, Grace", sendContext(listOf(grace), at, dates)?.subtitle)

    @Test
    fun aMailForLaterShowsItsTimeBeforeItHasAnyone() {
        val context = assertNotNull(sendContext(emptyList(), at, dates))
        assertIs<BarToken.Date>(context.token)
        assertEquals("8:00", context.subtitle)
        assertEquals("Wednesday, 14 October 2026, 8:00", context.description)
    }

    @Test
    fun aMailToNobodyWithoutATimeHasNothingToShow() = assertNull(sendContext(emptyList(), at = null, dates))
}
