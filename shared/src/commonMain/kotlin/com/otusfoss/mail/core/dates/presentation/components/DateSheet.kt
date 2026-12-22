package com.otusfoss.mail.core.dates.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.LocalTextStyle
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.withStyle
import com.otusfoss.core.designsystem.shared.overlays.components.SheetFrame
import com.otusfoss.core.designsystem.shared.overlays.elements.sheetBodyInset
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.overlays.SheetTokens
import com.otusfoss.core.settings.presentation.components.LocalDateFormatter
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.presentation.dateTitle
import kotlinx.datetime.LocalDate

/** A [date]'s sheet as of [today]: what it is and when, and where it came from. */
@Composable
fun DateSheet(
    date: MailDate,
    today: LocalDate,
    onDismiss: () -> Unit,
) {
    val title = LocalDateFormatter.current.dateTitle(date, today)
    SheetFrame(title, onDismiss, done = null, closeButton = true) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).sheetBodyInset(),
            verticalArrangement = Arrangement.spacedBy(SheetTokens.gap),
        ) {
            DateOrigin(date.source)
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
