package com.otusfoss.mail

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The Upcoming page, as the design's frames 19 and 20 draw it. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w412dp-h892dp-xxhdpi")
class UpcomingScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun comingDates() = inEveryTheme("page") { UpcomingScene.coming }

    @Test
    fun nothingComingUp() = inEveryTheme("empty") { UpcomingScene.empty }

    @Test
    fun longTitles() {
        compose.showUpcoming(UpcomingScene.long)
        compose.screenshot("upcoming/long_titles")
    }

    @Test
    @Config(fontScale = 2f)
    fun largeType() {
        // Without the bar: at this size its height depends on the bars earlier tests showed.
        compose.showUpcoming(UpcomingScene.long, actions = null)
        compose.screenshot("upcoming/large_type")
    }

    @Test
    @Config(qualifiers = "w320dp-h892dp-xxhdpi", fontScale = 2f)
    fun largeTypeNarrow() {
        compose.showUpcoming(UpcomingScene.longWithParcel, actions = null)
        compose.screenshot("upcoming/large_type_narrow")
    }

    @Test
    @Config(qualifiers = "w360dp-h800dp-xxhdpi")
    fun theNewYearNamesItsYearOnlyFarAhead() {
        compose.showUpcoming(UpcomingScene.turnOfYear)
        compose.screenshot("upcoming/turn_of_year")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun narrowScreen() {
        compose.showUpcoming()
        compose.screenshot("upcoming/narrow")
    }

    @Test
    fun rightToLeft() {
        compose.showUpcoming(direction = LayoutDirection.Rtl)
        compose.screenshot("upcoming/rtl")
    }

    @Test
    fun aRowReadsItsDateOnceAndHasNoDatePill() {
        compose.showUpcoming()

        val bill = "Read. Rechnung für Januar. From Wasserwerk Birkental. Due 29 Jan."

        compose.onNode(hasContentDescription(bill)).assertExists()
        compose.onNode(hasContentDescription("Show the date")).assertDoesNotExist()
    }

    private fun inEveryTheme(
        name: String,
        list: () -> DateList,
    ) = THEMES.forEach { base ->
        compose.showUpcoming(list(), base)
        compose.screenshot("upcoming/${name}_${base.name.lowercase()}")
    }

    private companion object {
        val THEMES = listOf(ThemeBase.Otus, ThemeBase.Light, ThemeBase.Black)
    }
}
