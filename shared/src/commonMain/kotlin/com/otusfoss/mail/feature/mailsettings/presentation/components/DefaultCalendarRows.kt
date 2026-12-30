package com.otusfoss.mail.feature.mailsettings.presentation.components

import com.otusfoss.core.accounts.domain.ConnectedAccount
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.settings.presentation.components.ChoiceRowSpec
import com.otusfoss.core.settings.presentation.components.SettingRowSpec
import com.otusfoss.core.settings.presentation.components.SettingsSectionSpec
import com.otusfoss.mail.core.calendars.presentation.components.CalendarSheet
import com.otusfoss.mail.feature.mailsettings.presentation.DefaultCalendarState

/**
 * Mail behavior's Default calendar rows: [inReading] among the Reading rows with one account,
 * else a [section] with a row for each account.
 */
class DefaultCalendarRows(
    val inReading: List<SettingRowSpec> = emptyList(),
    val section: SettingsSectionSpec? = null,
)

/** A row for each of [accounts] that has a calendar to add events to; none for the others. */
fun defaultCalendarRows(
    state: DefaultCalendarState,
    accounts: List<ConnectedAccount>,
): DefaultCalendarRows {
    val single = accounts.size == 1
    val rows =
        accounts.mapNotNull { account ->
            defaultCalendarRow(state, account.id, title = if (single) DEFAULT_CALENDAR_TITLE else account.username)
        }
    return if (single) {
        DefaultCalendarRows(inReading = rows)
    } else {
        DefaultCalendarRows(section = SettingsSectionSpec(DEFAULT_CALENDAR_TITLE, rows))
    }
}

private fun defaultCalendarRow(
    state: DefaultCalendarState,
    loginId: String,
    title: String,
): ChoiceRowSpec? {
    val calendars = state[loginId]?.calendars.orEmpty()
    val chosen = state[loginId]?.chosen ?: return null
    return ChoiceRowSpec(
        title,
        chosen.name,
        { onDismiss -> CalendarSheet(calendars, chosen, { state.pick(loginId, it) }, title, onDismiss) },
        calendars.map { it.name },
        Res.drawable.symbol_event,
        keywords = listOf(DEFAULT_CALENDAR_TITLE, "Events", "Invitations"),
    )
}

private const val DEFAULT_CALENDAR_TITLE = "Default calendar"
