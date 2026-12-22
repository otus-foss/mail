package com.otusfoss.mail.feature.inbox.presentation

import androidx.compose.runtime.saveable.Saver
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.storage.decodedOrNull
import com.otusfoss.mail.feature.inbox.domain.InboxFilters
import com.otusfoss.mail.feature.inbox.domain.StoredFilters

/** Keeps filters through activity recreation in the form saved views store them. */
val InboxFiltersSaver: Saver<InboxFilters, Any> =
    Saver(
        save = { JmapJson.encodeToString(StoredFilters.serializer(), StoredFilters.of(it)) },
        restore = { saved ->
            when (saved) {
                is String -> saved.decodedOrNull(StoredFilters.serializer())?.toFilters()
                is List<*> -> filtersFromLines(saved.filterIsInstance<String>())
                else -> null
            }
        },
    )
