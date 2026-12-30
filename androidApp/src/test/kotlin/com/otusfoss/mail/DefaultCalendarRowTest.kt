package com.otusfoss.mail

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_archive
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.settings.presentation.components.PageRowSpec
import com.otusfoss.mail.core.calendars.domain.CalendarChoice
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendar
import com.otusfoss.mail.feature.mailsettings.domain.DefaultCalendars
import com.otusfoss.mail.feature.mailsettings.presentation.DefaultCalendarState
import com.otusfoss.mail.feature.mailsettings.presentation.components.BehaviorPages
import com.otusfoss.mail.feature.mailsettings.presentation.components.ReadingSources
import com.otusfoss.mail.feature.mailsettings.presentation.components.TemplatesRow
import com.otusfoss.mail.feature.mailsettings.presentation.components.defaultCalendarRows
import com.otusfoss.mail.feature.mailsettings.presentation.screens.MailBehaviorScreen
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

private val CALENDARS =
    listOf(
        CalendarChoice("personal", "Personal", "#3d6fe3"),
        CalendarChoice("studio", "Studio", "#d9480f"),
        CalendarChoice("family", "Family", "#2f9e44"),
    )

/** Settings › Mail behavior › Default calendar, with one account and with two. */
@RunWith(RobolectricTestRunner::class)
class DefaultCalendarRowTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val picked = mutableListOf<Pair<String, String>>()

    private val server =
        object : DefaultCalendars {
            override suspend fun read(loginId: String) =
                DefaultCalendar(CALENDARS, CALENDARS[if (loginId == "ruby") 0 else 1], isSet = true)

            override suspend fun set(
                loginId: String,
                calendarId: String,
            ): DefaultCalendar {
                picked += loginId to calendarId
                return DefaultCalendar(CALENDARS, CALENDARS.first { it.id == calendarId }, isSet = true)
            }
        }

    private fun show(
        theme: ThemeBase,
        vararg usernames: String,
    ) {
        val accounts = usernames.map { ConnectedAccount(it.substringBefore('@'), it, it, "mail.example.org") }
        val state = DefaultCalendarState(server, CoroutineScope(Dispatchers.Unconfined), ToastState()) {}
        state.refresh(accounts.map { it.id })
        compose.show {
            OtusTheme(palette(theme)) {
                MailBehaviorScreen(
                    MailBehaviorState(),
                    folderPills = emptyList(),
                    startPages = emptyList(),
                    moveFolders = emptyList(),
                    BehaviorPages({}, {}, {}, {}, {}, TemplatesRow(0) {}, {}),
                    ReadingSources(
                        DateModelStatus.Off,
                        PageRowSpec("Storage", {}, icon = Res.drawable.symbol_archive),
                        defaultCalendarRows(state, accounts),
                    ),
                    onBack = {},
                )
            }
        }
    }

    /** Scrolls to the row after [title], so the row and what is around it are on screen. */
    private fun scrollPast(title: String) = compose.onNodeWithText(title).performScrollTo()

    private fun pickFromTheRow(theme: ThemeBase) {
        show(theme, "ruby@stein.example")
        scrollPast("Undo send")
        compose.onNodeWithText("Studio").assertDoesNotExist()
        compose.screenshot("settings/default_calendar_${theme.name.lowercase()}")

        compose.onNodeWithText("Default calendar").clickWithoutTouch()
        compose.onNode(hasText("Personal") and isSelectable()).assertIsSelected()
        compose.screenshot("settings/default_calendar_sheet_${theme.name.lowercase()}")

        compose.onNode(hasText("Studio") and isSelectable()).clickWithoutTouch()
        compose.onNodeWithText("Done").clickWithoutTouch()

        compose.onNodeWithText("Studio").assertIsDisplayed()
        assertEquals(listOf("ruby" to "studio"), picked)
    }

    @Test
    fun aPickFromTheRowIsSaved() = pickFromTheRow(ThemeBase.Otus)

    @Test
    fun theRowInTheLightTheme() = pickFromTheRow(ThemeBase.Light)

    @Test
    fun theRowInTheBlackTheme() = pickFromTheRow(ThemeBase.Black)

    @Test
    fun severalAccountsGetASectionWithARowEach() {
        show(ThemeBase.Otus, "ruby@stein.example", "ruby@studio.example")
        scrollPast("Undo send")

        compose.onNodeWithText("ruby@stein.example").assertIsDisplayed()
        compose.onNodeWithText("ruby@studio.example").assertIsDisplayed()
        compose.screenshot("settings/default_calendar_accounts")
    }

    @Test
    fun withoutACalendarThereIsNoRow() {
        show(ThemeBase.Otus)

        compose.onNodeWithText("Default calendar").assertDoesNotExist()
    }
}
