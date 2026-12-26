package com.otusfoss.mail.feature.read.presentation.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.mail.core.messages.domain.MailMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull

/**
 * The room the card above the bar takes with the gap under it, in pixels: its [height] now, and what each
 * page keeps free [under] its text to scroll clear of it. That room never gets smaller again: at the end
 * of a page the text would slide down as the card shrinks or goes.
 */
@Stable
internal class DockRoom {
    var height by mutableIntStateOf(0)

    private val resting = mutableStateMapOf<String, Int>()

    fun under(page: MailMessage): Int = resting[page.id] ?: 0

    /**
     * Gives [page] the room its card takes. A part that opens covers the text instead of moving it, so
     * nothing changes while [open] says one is. The card takes [turnMillis] to change to another page's,
     * and until then its height is not this page's.
     */
    suspend fun follow(
        page: MailMessage,
        turnMillis: Int,
        open: () -> Boolean,
    ) {
        if (resting.isNotEmpty()) delay(turnMillis.toLong())
        snapshotFlow { height.takeUnless { open() } }
            .filterNotNull()
            .collect { resting[page.id] = maxOf(under(page), it) }
    }
}
