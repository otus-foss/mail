package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_calendar_add_on
import com.otusfoss.core.designsystem.resources.symbol_edit_calendar
import com.otusfoss.core.designsystem.resources.symbol_event
import com.otusfoss.core.designsystem.resources.symbol_remove
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.shared.rows.components.GroupRow
import com.otusfoss.core.designsystem.shared.rows.components.RowGroup
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.motion.motionTween
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.movedTo
import com.otusfoss.mail.core.dates.presentation.dateTitle
import com.otusfoss.mail.core.messages.presentation.components.mailZone
import kotlinx.datetime.LocalDate

/**
 * A [date]'s sheet as of [today]: what it is and when, and where it came from. Change date hands the
 * date as chosen to [onChange], Remove date calls [onRemove], and Remove from calendar calls
 * [onUnsave], each after [onDismiss] closed the sheet. Add to calendar calls [onAdd] over the sheet,
 * which stays. A calendar row without its call does not show.
 */
@Composable
fun DateSheet(
    date: MailDate,
    today: LocalDate,
    onChange: (MailDate) -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
    onAdd: (() -> Unit)? = null,
    onUnsave: (() -> Unit)? = null,
) {
    var changing by remember(date) { mutableStateOf(false) }
    val zone = mailZone()
    val title = LocalDateFormatter.current.dateTitle(date, today)
    SheetFrame(title, onDismiss, done = null, closeButton = true) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).sheetBodyInset().animateContentSize(motionTween()),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            DateOrigin(date.source)
            RowGroup(
                listOfNotNull(
                    { GroupRow(Res.drawable.symbol_edit_calendar, "Change date", { changing = true }, opens = true) },
                    onAdd?.let { add ->
                        { GroupRow(Res.drawable.symbol_calendar_add_on, "Add to calendar", add, opens = true) }
                    },
                    onUnsave?.let { unsave ->
                        {
                            GroupRow(Res.drawable.symbol_event, "Remove from calendar", {
                                onDismiss()
                                unsave()
                            })
                        }
                    },
                    {
                        GroupRow(Res.drawable.symbol_remove, "Remove date", {
                            onDismiss()
                            onRemove()
                        })
                    },
                ),
            )
        }
    }
    if (changing) {
        DayAndTimePicker(date.day, date.time, today, onClose = { changing = false }) { day, time ->
            onDismiss()
            // Confirming what is there decides nothing, so a later mail can still change the date.
            val moved = date.movedTo(day, time, zone)
            if (moved != date) onChange(moved)
        }
    }
}

/**
 * The mail's words with the date's own marked, or that it is from the booking data. The words are the
 * sender's, so they run in their own direction, and stacked marks on them cannot draw over the sheet.
 */
@Composable
private fun DateOrigin(source: DateSource) {
    when (source) {
        is DateSource.Words -> {
            Text(
                quoted(source, mark = OtusColors.text1),
                Modifier.fillMaxWidth().clipToBounds(),
                color = OtusColors.text2,
                style = LocalTextStyle.current.copy(textDirection = TextDirection.Content),
            )
        }

        DateSource.Booking -> {
            Text("From the booking data in this mail", color = OtusColors.text2)
        }
    }
}

/** [words] in quotation marks, with the date in [mark]. Positions outside the text are pulled in. */
private fun quoted(
    words: DateSource.Words,
    mark: Color,
): AnnotatedString {
    val start = words.start.coerceIn(0, words.text.length)
    val end = words.end.coerceIn(start, words.text.length)
    return buildAnnotatedString {
        append('“')
        append(words.text.substring(0, start))
        withStyle(SpanStyle(color = mark)) { append(words.text.substring(start, end)) }
        append(words.text.substring(end))
        append('”')
    }
}
