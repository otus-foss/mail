package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.messages.domain.HtmlTextReader
import com.otusfoss.mail.feature.read.domain.HighlightRange
import com.otusfoss.mail.feature.read.presentation.HighlightRequest
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

/** Resolve the marks before the first WebView load so images and scroll position stay intact. */
@Composable
internal fun highlightedHtml(
    main: String,
    reader: HtmlTextReader?,
    request: HighlightRequest?,
): String? {
    if (reader == null || request == null) return main
    var result by remember(main, request) { mutableStateOf<String?>(null) }
    LaunchedEffect(main, request) {
        result =
            withContext(CpuScheduler.shared.on(WorkPriority.Immediate)) {
                try {
                    main.markPhrases(reader, request)
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    main
                }
            }
    }
    return result
}

internal suspend fun String.markPhrases(
    reader: HtmlTextReader,
    request: HighlightRequest,
): String {
    val start = TimeSource.Monotonic.markNow()
    val reading = reader.read(this)
    val selected =
        pagePhraseReader
            .read(
                listOf(reading.text),
                request.minimumWords,
                request.densityPercent,
                start,
                reading.protectedRanges.map { HighlightRange(it.first, it.last + 1) },
            )?.singleOrNull() ?: return this
    val ranges = selected.map { reading.sourceRanges(it.start until it.endExclusive) }
    if (ranges.isEmpty() || ranges.sumOf { it.size } > MAX_SPANS) return this
    return buildString {
        var from = 0
        for (phrase in ranges) {
            phrase.forEachIndexed { index, range ->
                appendRange(this@markPhrases, from, range.first)
                // A CSS background would change HtmlView’s page margins and dark-mode policy.
                append(HIGHLIGHT_START)
                if (index == 0) append(START_CORNERS)
                if (index == phrase.lastIndex) append(END_CORNERS)
                append("\">")
                appendRange(this@markPhrases, range.first, range.last + 1)
                append("</span>")
                from = range.last + 1
            }
        }
        appendRange(this@markPhrases, from, this@markPhrases.length)
    }
}

private const val MAX_SPANS = 128

private const val TINT = "rgba(128,128,128,.26)"
private const val HIGHLIGHT_START =
    "<span style=\"-webkit-box-decoration-break:slice;box-decoration-break:slice;" +
        "border-radius:0!important;box-shadow:inset 0 0 0 100em $TINT,0 0 0 .1em $TINT!important;"
private const val START_CORNERS = "border-start-start-radius:.28em!important;border-end-start-radius:.28em!important;"
private const val END_CORNERS = "border-start-end-radius:.28em!important;border-end-end-radius:.28em!important;"
