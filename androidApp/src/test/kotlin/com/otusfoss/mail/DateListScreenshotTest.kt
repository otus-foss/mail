package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** The Inbox with date pills, as the design's list frames draw it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class DateListScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun datesInTheInbox() = inEveryTheme("lists") { DateListScene.dates }

    @Test
    fun theDayBefore() = inEveryTheme("day_before") { DateListScene.dayBefore }

    /** Ink is the darkest theme with a line color of its own, so the faintest line. */
    @Test
    fun twoTicketsOnTop() =
        (THEMES + ThemeBase.Ink).forEach { base ->
            compose.showDateList(DateListScene.twoTickets, base)
            compose.screenshot("dates/tickets_${base.name.lowercase()}")
        }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun ticketsNarrowAndLarge() {
        RuntimeEnvironment.setFontScale(2f)
        compose.showDateList(DateListScene.twoTickets)
        compose.screenshot("dates/tickets_narrow_large")
    }

    @Test
    fun repliesUnderTheTickets() = inEveryTheme("replies") { DateListScene.repliesOnTop }

    /** The line between tickets and mail, partway through the last ticket leaving. */
    @Test
    fun theLineFollowsTheLastTicket() {
        val list = DateListScene.twoTickets
        var rows by mutableStateOf(list.rows)
        compose.showDateList(list, rows = { rows })
        compose.mainClock.autoAdvance = false

        compose.runOnUiThread { rows = rows.filterNot { it.id == "studio" } }
        repeat(MID_MOTION) { compose.mainClock.advanceTimeByFrame() }
        compose.screenshot("dates/tickets_line_moving")
        compose.mainClock.advanceTimeBy(SETTLED)
        compose.screenshot("dates/tickets_line_settled")
    }

    /** A screen tall enough for all twelve rows. */
    @Test
    @Config(qualifiers = "w412dp-h1200dp-xxhdpi")
    fun everyPill() = inEveryTheme("pills") { DateListScene.everyPill }

    @Test
    fun theSheetOverTheList() =
        THEMES.forEach { base ->
            compose.showDateList(DateListScene.dates, base)
            compose.onAllNodes(hasContentDescription("Show the date")).onFirst().clickWithoutTouch()
            compose.screenshot("dates/sheet_over_list_${base.name.lowercase()}")
        }

    @Test
    fun largeType() {
        RuntimeEnvironment.setFontScale(2f)
        compose.showDateList(DateListScene.dates)
        compose.screenshot("dates/lists_large_type")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun narrowScreen() {
        compose.showDateList(DateListScene.dates)
        compose.screenshot("dates/lists_narrow")
    }

    /** Where the longest pill has the least room. */
    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun longestPillNarrowAndLarge() {
        RuntimeEnvironment.setFontScale(2f)
        compose.showDateList(DateListScene.longestPill)
        compose.screenshot("dates/lists_longest_pill")
    }

    @Test
    fun rightToLeft() {
        compose.showDateList(DateListScene.dates, direction = LayoutDirection.Rtl)
        compose.screenshot("dates/lists_rtl")
    }

    private fun inEveryTheme(
        name: String,
        list: () -> DateList,
    ) = THEMES.forEach { base ->
        compose.showDateList(list(), base)
        compose.screenshot("dates/${name}_${base.name.lowercase()}")
    }

    private companion object {
        val THEMES = listOf(ThemeBase.Otus, ThemeBase.Light, ThemeBase.Black)
        const val MID_MOTION = 7
        const val SETTLED = 1_000L
    }
}
