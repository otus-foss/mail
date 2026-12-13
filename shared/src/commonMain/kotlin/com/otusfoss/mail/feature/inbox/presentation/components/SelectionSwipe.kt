package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.otusfoss.core.designsystem.shared.swipe.components.SwipeGroup
import kotlinx.coroutines.flow.filter

/**
 * The selected rows' shared slide: a swipe on one of them slides them all through [group]. Once
 * its action has run, [acted] clears the selection after the rows come back to rest, so they do
 * not jump back while the swiped row still slides.
 */
internal class SelectionSwipe {
    val group = SwipeGroup()
    private var acted by mutableStateOf(false)

    fun acted() {
        acted = true
    }

    /** Runs [onClear] each time a swipe on the selection has acted and the rows are at rest. */
    suspend fun clearAfterSlides(onClear: () -> Unit) {
        snapshotFlow { acted && !group.sliding }
            .filter { it }
            .collect {
                acted = false
                onClear()
            }
    }
}

/** A [SelectionSwipe] that clears the selection through [onClear]. */
@Composable
internal fun rememberSelectionSwipe(onClear: () -> Unit): SelectionSwipe {
    val swipe = remember { SelectionSwipe() }
    val currentClear by rememberUpdatedState(onClear)
    LaunchedEffect(swipe) { swipe.clearAfterSlides { currentClear() } }
    return swipe
}
