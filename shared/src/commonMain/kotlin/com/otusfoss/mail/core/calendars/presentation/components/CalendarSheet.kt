package com.otusfoss.mail.core.calendars.presentation.components

import androidx.compose.runtime.Composable
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceOptions
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceRow
import com.otusfoss.core.designsystem.shared.selection.components.ChoiceSheet
import com.otusfoss.core.designsystem.theme.colors.FolderColor
import com.otusfoss.mail.core.calendars.domain.CalendarChoice

/** The calendar's color as the nearest one the design system draws. */
internal val CalendarChoice.tint: FolderColor
    get() = FolderColor.nearest(color)

/** Where an event goes: one of the [calendars] the user can write to, with [chosen] marked. */
@Composable
internal fun CalendarSheet(
    calendars: List<CalendarChoice>,
    chosen: CalendarChoice,
    onSelect: (CalendarChoice) -> Unit,
    title: String = "Calendar",
    onDismiss: () -> Unit,
) {
    ChoiceSheet(
        title,
        ChoiceOptions(calendars, chosen),
        row = { ChoiceRow(it.name, swatch = it.tint) },
        onSelect = onSelect,
        onDismiss = onDismiss,
    )
}
