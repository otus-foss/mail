package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.feature.inbox.domain.SavedView

/** The user's saved views by name, written to [store] before they are shown. */
class SavedViewsState(
    private val store: DeviceStore<String, SavedView>? = null,
) {
    var views by mutableStateOf(saved().orEmpty())
        private set

    fun of(id: String): SavedView? = views.firstOrNull { it.id == id }

    /** Adds [view], or replaces the one with its id. */
    fun save(view: SavedView) = change { it + (view.id to view) }

    fun delete(id: String) = change { it - id }

    private fun change(update: (Map<String, SavedView>) -> Map<String, SavedView>) {
        store?.update(update)
        views = saved() ?: update(views.associateBy { it.id }).sorted()
    }

    private fun saved(): List<SavedView>? = store?.read()?.sorted()

    private fun Map<String, SavedView>.sorted(): List<SavedView> =
        values.sortedWith(compareBy({ it.name.lowercase() }, { it.id }))
}
