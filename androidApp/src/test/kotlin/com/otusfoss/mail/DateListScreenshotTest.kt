package com.otusfoss.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.RowDates
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.minutes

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
            show(DateListScene.dates, base)
            compose.onAllNodes(hasContentDescription("Show the date")).onFirst().performClick()
            compose.screenshot("dates/sheet_over_list_${base.name.lowercase()}")
        }

    @Test
    fun largeType() {
        RuntimeEnvironment.setFontScale(2f)
        show(DateListScene.dates, ThemeBase.Otus)
        compose.screenshot("dates/lists_large_type")
    }

    @Test
    @Config(qualifiers = "w320dp-h640dp-xxhdpi")
    fun narrowScreen() {
        show(DateListScene.dates, ThemeBase.Otus)
        compose.screenshot("dates/lists_narrow")
    }

    @Test
    fun rightToLeft() {
        show(DateListScene.dates, ThemeBase.Otus, LayoutDirection.Rtl)
        compose.screenshot("dates/lists_rtl")
    }

    private fun inEveryTheme(
        name: String,
        list: () -> DateList,
    ) = THEMES.forEach { base ->
        show(list(), base)
        compose.screenshot("dates/${name}_${base.name.lowercase()}")
    }

    private fun show(
        list: DateList,
        base: ThemeBase,
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        val clock = MailClock({ list.now.toInstant(TimeZone.UTC) }, { TimeZone.UTC })
        clock.read()
        val inbox = MessageFolder("in", listOf("Inbox"), MailboxRole.Inbox)
        val look =
            RowLook(
                codeEnds = CodeEnds({ true }) { 10.minutes },
                dates =
                    RowDates(
                        mailDates(*list.dates.toList().toTypedArray()),
                        ToastState(),
                        mapOf("acc" to mapOf(inbox.id to inbox)),
                    ),
            )
        val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots, "en_US")
        compose.show {
            val scope = rememberCoroutineScope()
            val filters = remember { InboxFilterState(scope = scope, counter = { _, _ -> UNREAD }) }
            CompositionLocalProvider(
                LocalToday provides list.now.date,
                LocalMailClock provides clock,
                LocalDateFormatter provides formatter,
                LocalLayoutDirection provides direction,
            ) {
                OtusTheme(palette(base)) {
                    Box(Modifier.fillMaxSize().background(OtusColors.bgRegular)) {
                        InboxScreen(
                            list.rows,
                            dateFormatter = formatter,
                            context =
                                inboxContext {
                                    this.filters = filters
                                    filterOptions = FilterPanelFixtures.options
                                    rowLook = look
                                },
                        )
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    private companion object {
        const val UNREAD = 2L
        val THEMES = listOf(ThemeBase.Otus, ThemeBase.Light, ThemeBase.Black)
    }
}
