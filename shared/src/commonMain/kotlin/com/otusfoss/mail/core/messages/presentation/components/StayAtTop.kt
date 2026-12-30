package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot

/**
 * Shows rows that arrive above the first one when the list was at the top; [firstId] is the row that
 * is first now. A lazy list keeps the row in view in place, which would leave the new ones above the
 * screen.
 */
@Composable
internal fun StayAtTop(
    listState: LazyListState,
    firstId: String?,
) {
    // Read while composing the new first row, before the list measures it and moves down; reading
    // without observation keeps scrolling from recomposing this.
    val wasAtTop =
        remember(firstId) {
            Snapshot.withoutReadObservation {
                listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
            }
        }
    LaunchedEffect(firstId) { if (wasAtTop) listState.scrollToItem(0) }
}
