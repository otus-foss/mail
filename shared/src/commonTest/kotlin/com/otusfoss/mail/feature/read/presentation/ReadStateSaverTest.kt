package com.otusfoss.mail.feature.read.presentation

import androidx.compose.runtime.saveable.SaverScope
import com.otusfoss.mail.core.files.StoredFile
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.testing.mailMessage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A recreated screen returns to the page it showed, with the viewer on the same file. */
class ReadStateSaverTest {
    private val row = mailMessage("m1")
    private val file = MailAttachment("plan.pdf", "application/pdf", size = 10, blobId = "b1")
    private val viewed = ViewedFile(row.id, file, StoredFile("/tmp/plan.pdf", file.name, file.type, 12, kept = true))

    private fun recreated(state: ReadState): ReadState {
        val saver = ReadState.saver(row)
        val saved = with(saver) { SaverScope { true }.save(state) }
        return checkNotNull(saver.restore(checkNotNull(saved)))
    }

    @Test
    fun thePageAndTheViewedFileSurvive() {
        val state = ReadState(row)
        state.shownId = row.id
        state.viewed = viewed

        val restored = recreated(state)

        assertEquals(row.id, restored.shownId)
        assertEquals(viewed, restored.viewed)
    }

    @Test
    fun aMailWithoutAViewedFileKeepsTheViewerClosed() {
        val restored = recreated(ReadState(row))

        assertNull(restored.shownId)
        assertNull(restored.viewed)
    }
}
