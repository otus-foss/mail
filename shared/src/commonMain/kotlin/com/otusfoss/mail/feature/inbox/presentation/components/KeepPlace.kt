package com.otusfoss.mail.feature.inbox.presentation.components

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import com.otusfoss.mail.feature.inbox.presentation.ListPlace

/** Saves the last row [place] needs with the screen's state. Call it before the list loads. */
@Composable
fun RestoredPlace(place: ListPlace) {
    rememberSaveable(saver = Saver<Unit, String>(save = { place.last }, restore = { place.restored = it })) {}
}

/** Tells [place] which rows [scroll] shows once it left the top. */
@Composable
internal fun KeepRowsInView(
    place: ListPlace,
    scroll: LazyListState,
) = Reported(place, { scroll.rowsInView() }) { place.inView = it }

/** Tells [place] which of [rows] are open, held, or selected. */
@Composable
internal fun KeepRowsInUse(
    place: ListPlace,
    rows: InboxRows,
) = Reported(place, { rows.inUse() }) { place.inUse = it }

/** Gives [report] the [ids] of this screen. Another page over this one keeps the last answer. */
@Composable
private fun Reported(
    place: ListPlace,
    ids: () -> List<String>,
    report: (() -> List<String>) -> Unit,
) {
    val current by rememberUpdatedState(ids)
    DisposableEffect(place) {
        report { current() }
        onDispose {
            val last = current()
            report { last }
        }
    }
}

private fun LazyListState.rowsInView(): List<String> =
    if (firstVisibleItemIndex == 0) emptyList() else layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }

private fun InboxRows.inUse(): List<String> = (listOfNotNull(opened, previewed) + selected).map { it.id }
