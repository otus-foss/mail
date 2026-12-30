package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlin.math.sign

/**
 * When the Read view's header is [small]: once the page scrolls down past [room] pixels, which the
 * full header needs, until it scrolls up again. A move counts after [slop] pixels one way, so a
 * resting finger changes nothing.
 */
@Stable
internal class HeaderShrink(
    private val room: Float,
    private val slop: Float,
) {
    var small: Boolean by mutableStateOf(false)
        private set

    /** Whether the full header came back in the middle of a page, where the lines are out of sight. */
    var returned: Boolean by mutableStateOf(false)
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
            travel > slop -> small = true
            travel < -slop -> show()
        }
        if (small || (above != null && above <= 0f)) returned = false
    }

    private fun show() {
        if (small) returned = true
        small = false
    }

    /** Starts over on another page, with the full header. */
    fun reset() {
        last = null
        travel = 0f
        small = false
        returned = false
    }
}
