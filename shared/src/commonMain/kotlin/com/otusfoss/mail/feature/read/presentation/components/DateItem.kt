package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.designsystem.mail.read.components.MailItem
import com.otusfoss.core.designsystem.mail.read.components.MailWord
import com.otusfoss.core.designsystem.mail.read.components.pullsOpen
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.presentation.SHOW_DATE
import com.otusfoss.mail.core.dates.presentation.dateTitle
import com.otusfoss.mail.core.dates.presentation.key
import com.otusfoss.mail.feature.read.presentation.ReadSheet
import com.otusfoss.mail.feature.read.presentation.ReadState

/**
 * The conversation's [date] on its card, which opens the date's sheet. It looks up whether the date
 * is in the calendar while it shows, and says what [dateFace] decides.
 */
@Composable
internal fun DateItem(
    lines: PageLines,
    date: PageFact.Date,
) {
    val dated = date.dated
    val format = LocalDateFormatter.current
    val events = lines.act.services.events
    LaunchedEffect(dated.key()) { events.watch(dated) }
    LoadTicketMail(lines, date)
    val face = lines.dateFace(date, format)
    MailItem(
        Res.drawable.symbol_event,
        format.dateTitle(dated.date, date.today),
        modifier = Modifier.pullsOpen(ReadSheet.Date(dated)),
        detail = face.detail,
        action = face.step,
        whole = true,
        onClickLabel = SHOW_DATE,
        onClick = { lines.state.sheet = ReadSheet.Date(dated) },
    )
}

/** The day of [fact] in the row of words, which opens the date's sheet. */
internal fun ReadState.dateWord(
    fact: PageFact.Date,
    format: DateFormatter,
): MailWord =
    MailWord(
        PageFact.Date::class,
        Res.drawable.symbol_event,
        format.dateTitle(fact.dated.date, fact.today),
        onClickLabel = SHOW_DATE,
        pulls = ReadSheet.Date(fact.dated),
    ) { sheet = ReadSheet.Date(fact.dated) }
