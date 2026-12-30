package com.otusfoss.mail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.LayoutDirection
import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.colors.ThemeBase
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.codes.presentation.CodeEnds
import com.otusfoss.mail.core.dates.domain.DateCalendar
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.feature.inbox.presentation.InboxFilterState
import com.otusfoss.mail.feature.inbox.presentation.InboxStatus
import com.otusfoss.mail.feature.inbox.presentation.RowDates
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes

/**
 * Shows [list] as the Inbox in [base]'s colors, with [calendar] behind its dates; [page] makes it
 * another list's page. [rows] are read again when they change, as after a filed mail.
 */
internal fun AndroidComposeTestRule<*, MainActivity>.showDateList(
    list: DateList,
    base: ThemeBase = ThemeBase.Otus,
    direction: LayoutDirection = LayoutDirection.Ltr,
    calendar: DateCalendar = ScreenCalendar(),
    status: InboxStatus = InboxStatus(),
    actions: MessageActions? = null,
    rows: () -> List<MailMessage> = { list.rows },
    page: InboxContextBuilder.() -> Unit = {},
) {
    val clock = MailClock({ list.now.toInstant(TimeZone.UTC) }, { TimeZone.UTC })
    clock.read()
    val inbox = MessageFolder("in", listOf("Inbox"), MailboxRole.Inbox)
    val events = DateEvents(mailDates(*list.dates.toList().toTypedArray()), calendar)
    val look =
        RowLook(
            codeEnds = CodeEnds({ true }) { 10.minutes },
            dates = RowDates(events, ToastState(), mapOf("acc" to mapOf(inbox.id to inbox))),
        )
    val formatter = DateFormatter(DateFormatPreference.DayMonthYearDots, "en_US")
    show {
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
                        rows(),
                        dateFormatter = formatter,
                        status = status,
                        messageActions = actions,
                        context =
                            inboxContext {
                                this.filters = filters
                                filterOptions = FilterPanelFixtures.options
                                rowLook = look
                                page()
                            },
                    )
                }
            }
        }
    }
    waitForIdle()
}

private const val UNREAD = 2L
