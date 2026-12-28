package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import com.otusfoss.mail.core.messages.domain.MailMessage

/**
 * The row whose preview is open: the ids of its mail, none while no preview is, whether it was held
 * in the search room rather than in the list, [inSearch], and its [place] in the window.
 */
@Stable
internal class PreviewHold(
    ids: MutableState<List<String>> = mutableStateOf(emptyList()),
    inSearch: MutableState<Boolean> = mutableStateOf(false),
) {
    var ids by ids
        private set
    var inSearch by inSearch
        private set

    private var listed = false

    /** Where the row was last drawn, which it keeps when it leaves the list; null until it is drawn. */
    var place by mutableStateOf<Rect?>(null)

    fun start(
        message: MailMessage,
        inSearch: Boolean,
    ) {
        place = null
        this.inSearch = inSearch
        ids = message.sourceRowIds
    }

    fun end() {
        ids = emptyList()
    }

    /**
     * Ends the hold once its [row] leaves the list, so the preview does not open again when the row
     * returns. A restored hold waits for its row to load.
     */
    fun follow(row: MailMessage?) {
        if (listed && row == null) end()
        listed = row != null
    }
}

/** The held row, whose preview stays open across a recreated screen. */
@Composable
internal fun rememberPreviewHold(): PreviewHold {
    val ids = rememberSaveable { mutableStateOf(emptyList<String>()) }
    val inSearch = rememberSaveable { mutableStateOf(false) }
    return remember { PreviewHold(ids, inSearch) }
}

/** Tells [hold] where [message]'s row is while its preview is open, held [inSearch] or in the list. */
internal fun Modifier.placesPreview(
    hold: PreviewHold,
    message: MailMessage,
    inSearch: Boolean = false,
): Modifier =
    if (hold.inSearch == inSearch && hold.ids == message.sourceRowIds) {
        onGloballyPositioned { hold.place = it.boundsInWindow() }
    } else {
        this
    }
