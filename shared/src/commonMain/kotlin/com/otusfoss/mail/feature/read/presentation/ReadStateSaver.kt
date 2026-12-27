package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import com.otusfoss.mail.core.messages.domain.MailMessage

/**
 * Keeps the page on screen across a recreated screen, with where its text was scrolled and whether
 * its files were open; the pages load again.
 */
fun ReadState.Companion.saver(row: MailMessage): Saver<ReadState, Any> =
    listSaver(
        save = { state ->
            val id = state.shownId
            // An HTML page keeps its own place, which nothing can set yet.
            val scroll =
                state.pages
                    .firstOrNull { it.id == id }
                    ?.let(state::scroll)
                    ?.takeUnless { it.showsHtml }
            // A screen recreated again before the body came back still holds where it was.
            val point = state.resume?.takeIf { it.first == id }?.second ?: scroll?.point
            listOf(id, point?.item, point?.offset, id != null && state.openLines.isOpen(id, PageLine.Files))
        },
        restore = { saved ->
            val (id, item, offset) = saved
            ReadState(row).apply {
                shownId = id as String?
                if (id != null && item != null) resume = id to ScrollPoint(item as Int, offset as Float)
                if (id != null && saved.last() == true) openLines.toggle(id, PageLine.Files)
            }
        },
    )
