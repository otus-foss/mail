package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.otusfoss.core.designsystem.mail.read.components.ContextLine
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.presentation.dateTitle
import com.otusfoss.mail.core.dates.presentation.key
import com.otusfoss.mail.feature.read.presentation.ReadSheet

/**
 * The line of the conversation's [date], which opens the date's sheet. It looks up whether the date
 * is in the calendar while it shows, and says what [dateFace] decides.
 */
@Composable
internal fun DateLine(
    lines: PageLines,
    date: PageFact.Date,
) {
    val dated = date.dated
    val format = LocalDateFormatter.current
    val events = lines.act.services.events
    LaunchedEffect(dated.key()) { events.watch(dated) }
    LoadTicketMail(lines, date)
    val face = lines.dateFace(date, format)
    ContextLine(
        Res.drawable.symbol_event,
        format.dateTitle(dated.date, date.today),
        detail = face.detail,
        action = face.step,
        wholeTitle = true,
        onClickLabel = "Show the date",
        onClick = { lines.state.sheet = ReadSheet.Date(dated) },
    )
}
