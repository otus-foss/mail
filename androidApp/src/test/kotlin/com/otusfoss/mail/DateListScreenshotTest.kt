package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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

    /** A screen tall enough for all twelve rows. */
    @Test
    @Config(qualifiers = "w412dp-h1200dp-xxhdpi")
    fun everyPill() = inEveryTheme("pills") { DateListScene.everyPill }

    @Test
    fun theSheetOverTheList() =
        THEMES.forEach { base ->
            compose.showDateList(DateListScene.dates, base)
            compose.onAllNodes(hasContentDescription("Show the date")).onFirst().performClick()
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
    }
}
