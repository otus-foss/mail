package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import com.otusfoss.core.designsystem.theme.colors.OtusColors
import com.otusfoss.core.designsystem.theme.tokens.content.ReadTokens
import com.otusfoss.mail.core.text.presentation.components.LinkedText
import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.presentation.HighlightRequest
import com.otusfoss.mail.feature.read.presentation.PhraseReader
import com.otusfoss.mail.feature.read.presentation.PlainPage
import kotlin.time.TimeSource

internal val pagePhraseReader by lazy { PhraseReader() }

/** Each request owns fresh state, even on A to B to A. Late writes cannot reach the next page. */
@Composable
internal fun rememberHighlights(
    request: HighlightRequest?,
    page: PlainPage,
): List<List<HighlightRange>>? {
    if (request == null) return null
    var marks by remember(request, page) { mutableStateOf(List(page.chunks.size) { emptyList<HighlightRange>() }) }
    LaunchedEffect(request, page) {
        // First use also pays for creating the reader.
        val start = TimeSource.Monotonic.markNow()
        val found = pagePhraseReader.read(page.chunks, request.minimumWords, request.densityPercent, start)
        if (found != null) marks = found
    }
    return marks
}

/** Draw on the existing layout so neither wrapping nor selection changes. */
private fun Modifier.phraseBackground(
    text: String,
    marks: List<HighlightRange>?,
    layout: State<TextLayoutResult?>?,
): Modifier {
    if (marks.isNullOrEmpty() || layout == null) return this
    return drawWithCache {
        val measured = layout.value?.takeIf { it.layoutInput.text.text == text }
        val paths = marks.mapNotNull { measured?.phraseOutline(it, padding = 2.dp.toPx(), radius = 5.dp.toPx()) }
        onDrawBehind { paths.forEach { drawPath(it, OtusColors.selectedFill) } }
    }
}

/**
 * A piece of the text, with its links. Each paragraph takes the direction of its first letter, so
 * Arabic or Hebrew reads right to left; the full width lets it start at the right edge.
 */
@Composable
internal fun PlainText(
    text: String,
    marks: List<HighlightRange>?,
) {
    val layout = if (marks == null) null else remember(text) { mutableStateOf<TextLayoutResult?>(null) }
    LinkedText(
        text,
        Modifier.fillMaxWidth().phraseBackground(text, marks, layout),
        LocalTextStyle.current.copy(lineHeight = ReadTokens.textLineHeight, textDirection = TextDirection.Content),
        onTextLayout = { layout?.value = it },
    )
}
