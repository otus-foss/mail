package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.LocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals

class PresetTimeTest {
    @Test
    fun aFridayAfternoonOffersTheEveningTomorrowAndMonday() {
        val choices = presetTimes(LocalDateTime(2026, 10, 16, 14, 30))
        assertEquals(
            listOf(
                PresetTime.ThisEvening to LocalDateTime(2026, 10, 16, 18, 0),
                PresetTime.TomorrowMorning to LocalDateTime(2026, 10, 17, 8, 0),
                PresetTime.MondayMorning to LocalDateTime(2026, 10, 19, 8, 0),
            ),
            choices,
        )
    }

    @Test
    fun theEveningGoesAtFiveAndMondayOnlyComesNearTheWeekend() {
        val tuesday = presetTimes(LocalDateTime(2026, 10, 13, 17, 0))
        assertEquals(listOf(PresetTime.TomorrowMorning), tuesday.map { it.first })
        val sunday = presetTimes(LocalDateTime(2026, 10, 18, 9, 0))
        assertEquals(LocalDateTime(2026, 10, 19, 8, 0), sunday.last().second)
    }
}
