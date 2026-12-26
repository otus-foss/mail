package com.otusfoss.mail.feature.read.presentation

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.core.designsystem.mail.read.elements.HtmlScroll

/**
 * Where one page of the Read view is scrolled to, whether its body is [html] or a [list] of text. The
 * list starts with the room above the text as its first item, so both read the same at the top.
 */
@Stable
internal class PageScroll(
    val list: LazyListState = LazyListState(),
    val html: HtmlScroll = HtmlScroll(),
) {
    /** Whether the page shows HTML. */
    var showsHtml: Boolean by mutableStateOf(false)

    /** What a drag on the parts over the page scrolls. */
    val target: ScrollableState get() = if (showsHtml) html else list

    val point: ScrollPoint
        get() =
            if (showsHtml) {
                ScrollPoint(0, html.offset, html.atEnd)
            } else {
                ScrollPoint(
                    list.firstVisibleItemIndex,
                    list.firstVisibleItemScrollOffset.toFloat(),
                    atEnd = !list.canScrollForward,
                )
            }
}

/**
 * A place in a page: [offset] pixels into its [item], and whether its end is on screen. The room above the
 * text belongs to item 0.
 */
internal data class ScrollPoint(
    val item: Int,
    val offset: Float,
    val atEnd: Boolean = false,
) {
    /** How far the start of the text moved up; null once it is far out of sight. */
    val aboveText: Float? get() = offset.takeIf { item == 0 }

    /**
     * How far the page moved from [other] to here, down when positive. Between two items their heights
     * are unknown, so only the part inside one of them counts.
     */
    fun travelFrom(other: ScrollPoint): Float =
        when {
            item == other.item -> offset - other.offset
            item > other.item -> offset
            else -> -other.offset
        }
}
