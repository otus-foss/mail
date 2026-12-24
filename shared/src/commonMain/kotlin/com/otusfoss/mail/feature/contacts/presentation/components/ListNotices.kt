package com.otusfoss.mail.feature.contacts.presentation.components

import androidx.compose.foundation.lazy.LazyListScope
import com.otusfoss.core.designsystem.resources.Res
import com.otusfoss.core.designsystem.resources.symbol_cloud_off
import com.otusfoss.core.designsystem.resources.symbol_group
import com.otusfoss.core.designsystem.resources.symbol_person_search
import com.otusfoss.core.designsystem.shared.rows.elements.RowButton
import com.otusfoss.core.designsystem.shared.settings.components.SettingRow
import com.otusfoss.mail.feature.contacts.domain.ContactBook
import com.otusfoss.mail.feature.contacts.domain.PossibleDuplicate

/**
 * The rows above the contact list: changes [waiting] to sync, the first possible [duplicate] out of
 * [duplicates], and a [readOnly] book someone shares.
 */
internal class ListNotices(
    val readOnly: ContactBook?,
    val waiting: Int,
    val duplicate: PossibleDuplicate?,
    val duplicates: Int,
) {
    /** How many rows the list shows, so the letter positions can skip them. */
    val count: Int get() = listOfNotNull(readOnly, waiting.takeIf { it > 0 }, duplicate).size
}

/** Adds a row for each notice; the duplicate row's Review button calls [onReviewDuplicate]. */
internal fun LazyListScope.notices(
    notices: ListNotices,
    onReviewDuplicate: () -> Unit,
) {
    if (notices.waiting > 0) {
        item("waiting") {
            val changes = if (notices.waiting == 1) "1 change" else "${notices.waiting} changes"
            SettingRow(
                "$changes not synced yet",
                onClick = null,
                description = "They sync when you’re back online.",
                icon = Res.drawable.symbol_cloud_off,
            )
        }
    }
    if (notices.duplicate != null) {
        item("duplicate") {
            val duplicates =
                if (notices.duplicates ==
                    1
                ) {
                    "1 possible duplicate"
                } else {
                    "${notices.duplicates} possible duplicates"
                }
            SettingRow(duplicates, onClick = null, icon = Res.drawable.symbol_person_search) {
                RowButton("Review", onReviewDuplicate)
            }
        }
    }
    notices.readOnly?.let { book ->
        item("read-only") {
            SettingRow(
                "${book.sharedBy ?: "Someone"} shares ${book.name} with you",
                onClick = null,
                description = "You can read it, not change it.",
                icon = Res.drawable.symbol_group,
            )
        }
    }
}
