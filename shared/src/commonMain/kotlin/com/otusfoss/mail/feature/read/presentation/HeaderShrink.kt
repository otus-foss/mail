package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.sign

/**
 * When the Read view's header is [small], and the card above the bar [folded] behind it: once the page
 * scrolls down past [room] pixels, which the full header needs, until it scrolls up again. The card also
 * comes back at the end of the page, where there is nothing left to read. A move counts after [slop]
 * pixels one way, so a resting finger changes nothing.
 */
@Stable
internal class HeaderShrink(
    private val room: Float,
    private val slop: Float,
) {
    var small: Boolean by mutableStateOf(false)
        private set

    var folded: Boolean by mutableStateOf(false)
        private set

    private var last: ScrollPoint? = null
    private var travel = 0f

    fun follow(point: ScrollPoint) {
        val moved = last?.let(point::travelFrom) ?: 0f
        last = point
        travel = if (travel.sign == moved.sign || moved == 0f) travel + moved else moved
        val above = point.aboveText
        when {
            above != null && above <= room -> show()
            travel > slop -> hide(reading = moved > 0f)
            travel < -slop -> show()
        }
        if (point.atEnd) folded = false
    }

    private fun show() {
        small = false
        folded = false
    }

    /** The end of the page can move away without a scroll, such as when the card grows, which folds nothing. */
    private fun hide(reading: Boolean) {
        small = true
        if (reading) folded = true
    }

    /** Starts over on another page, with the full header and the card. */
    fun reset() {
        last = null
        travel = 0f
        show()
    }
}
