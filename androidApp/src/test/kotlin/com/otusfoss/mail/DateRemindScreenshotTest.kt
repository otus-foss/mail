package com.otusfoss.mail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.theme.colors.OtusPalette
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.mail.core.messages.presentation.components.ReadyTime
import com.otusfoss.mail.core.reminders.presentation.components.ReminderSheet
import kotlinx.datetime.LocalDateTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Frames 4 to 6 of the due date design: the strip's Remind me, the sheet, and the strip once set. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateRemindScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val dayBefore = LocalDateTime(2027, 1, 28, 8, 0)
    private val reminding = ScreenReminders()
    private val context = dateContext(listOf(DateScene.bill), mailDates("bill" to DateScene.due))

    @Test
    fun theStripInOtus() = strips(OtusPalette.Otus, "otus")

    @Test
    fun theStripInLight() = strips(palette(ThemeBase.Light), "light")

    @Test
    fun theStripInBlack() = strips(palette(ThemeBase.Black), "black")

    @Test
    fun theSheetInOtus() = sheet("otus", OtusPalette.Otus)

    @Test
    fun theSheetInLight() = sheet("light", palette(ThemeBase.Light))

    @Test
    fun theSheetInBlack() = sheet("black", palette(ThemeBase.Black))

    @Test
    fun theSheetWithTheDayBeforeInUse() = sheet("chosen", chosen = dayBefore)

    @Test
    fun theStripInLargeText() = strips(OtusPalette.Otus, "large_text", fontScale = 2f)

    @Test
    fun theSheetInLargeText() = sheet("large_text", fontScale = 2f)

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theStripOnANarrowScreen() = strips(OtusPalette.Otus, "narrow")

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theStripOnANarrowScreenInLargeText() = strips(OtusPalette.Otus, "narrow_large_text", fontScale = 2f)

    @Test
    @Config(qualifiers = "w320dp-h640dp-xhdpi")
    fun theSheetOnANarrowScreen() = sheet("narrow")

    @Test
    fun theStripMirrored() = strips(OtusPalette.Otus, "mirrored", direction = LayoutDirection.Rtl)

    @Test
    fun theSheetMirrored() = sheet("mirrored", direction = LayoutDirection.Rtl)

    private fun strips(
        palette: OtusPalette,
        name: String,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        compose.showDated(DateScene.bill, context, palette, fontScale, direction, reminding.actions)
        compose.waitForNode(hasText("Remind me"))
        compose.screenshot("read/date_remind_$name")

        compose.runOnUiThread { reminding.waits = dayBefore }
        compose.waitForNode(hasText("Change"))
        compose.screenshot("read/date_reminds_$name")
    }

    private fun sheet(
        name: String,
        palette: OtusPalette = OtusPalette.Otus,
        fontScale: Float = 1f,
        direction: LayoutDirection = LayoutDirection.Ltr,
        chosen: LocalDateTime? = null,
    ) {
        compose.show {
            Sized(fontScale, direction) {
                // Composed first, since its theme paints a page that would hide the mail. The sheet is a window above.
                SheetOfTheDayBefore(palette, chosen)
                DatedScreen(DateScene.bill, context, palette, actions = reminding.actions)
            }
        }
        compose.withStatusBar()
        compose.waitForNode(hasText("The day before"))
        compose.screenshot("reminders/sheet_day_before_$name")
    }

    @Composable
    private fun Sized(
        fontScale: Float,
        direction: LayoutDirection,
        content: @Composable () -> Unit,
    ) {
        val density = Density(LocalDensity.current.density, fontScale)
        CompositionLocalProvider(
            LocalDensity provides density,
            LocalLayoutDirection provides direction,
            content = content,
        )
    }

    @Composable
    private fun SheetOfTheDayBefore(
        palette: OtusPalette,
        chosen: LocalDateTime?,
    ) = DatedTheme(palette) {
        ReminderSheet(
            // The Sunday of the design, so its evening and its Monday are the other times.
            LocalDateTime(2027, 1, 24, 10, 0),
            chosen,
            onRemind = {},
            onDismiss = {},
            first = ReadyTime("The day before", Res.drawable.symbol_event, dayBefore),
        )
    }
}
