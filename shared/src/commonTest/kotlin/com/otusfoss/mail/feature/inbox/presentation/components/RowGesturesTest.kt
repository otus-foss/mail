package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.FolderCleanup
import com.otusfoss.mail.core.messages.presentation.MessageActions
import com.otusfoss.mail.feature.inbox.presentation.actions.offerActions
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RowGesturesTest {
    private val first = message("first")
    private val second = message("second")
    private val other = message("other")
    private val preview = PreviewHold()
    private val toggled = mutableListOf<String>()

    @Test
    fun aSwipeWithNothingSelectedActsOnItsRow() {
        assertEquals(listOf(other), gestures(emptyList()).swiped(other))
    }

    @Test
    fun aSwipeOnASelectedRowActsOnTheWholeSelection() {
        assertEquals(listOf(first, second), gestures(listOf(first, second)).swiped(second))
    }

    @Test
    fun anUnselectedRowDoesNotSwipeWhileOthersAreSelected() {
        assertNull(gestures(listOf(first, second)).swiped(other))
    }

    @Test
    fun aHoldOpensThePreviewAndSelectsNothing() {
        val hold = checkNotNull(gestures(emptyList()).hold(first))
        assertEquals("Preview", hold.label)
        hold.onHold()
        assertEquals(listOf("first"), preview.ids)
        assertEquals(emptyList(), toggled)
        checkNotNull(hold.onSelect)()
        assertEquals(listOf("first"), toggled)
    }

    @Test
    fun aHoldTogglesItsRowWhileOthersAreSelected() {
        val hold = checkNotNull(gestures(listOf(first)).hold(second))
        hold.onHold()
        assertNull(hold.label)
        checkNotNull(hold.onSelect)()
        assertEquals(listOf("second", "second"), toggled)
        assertEquals(emptyList(), preview.ids)
    }

    @Test
    fun aHeldDraftIsSelectedSinceItOpensInWrite() {
        val draft = first.copy(attributes = MailAttributes(draft = true))
        val hold = checkNotNull(gestures(emptyList()).hold(draft))
        hold.onHold()
        checkNotNull(hold.onSelect)()
        assertEquals(listOf("first", "first"), toggled)
        assertNull(gestures(emptyList()).hold(draft, inSearch = true))
    }

    @Test
    fun aRowInTheSearchRoomPreviewsButNeverSelects() {
        val hold = checkNotNull(gestures(emptyList()).hold(first, inSearch = true))
        hold.onHold()
        assertTrue(preview.inSearch)
        assertNull(hold.onSelect)
        assertNull(gestures(listOf(second)).hold(first, inSearch = true))
    }

    @Test
    fun anAvatarInScheduledSelectsNothing() {
        val scheduled =
            FolderCleanup(
                role = { MailboxRole.Scheduled },
                listRole = { MailboxRole.Scheduled },
                onNotSpam = { _, _ -> },
                canDelete = { false },
                onDelete = {},
                emptying = { null },
            )
        val hold = checkNotNull(gestures(emptyList(), offerActions(cleanup = scheduled)).hold(first))
        assertNull(hold.onSelect)
    }

    private fun gestures(
        selected: List<MailMessage>,
        actions: MessageActions? = null,
    ) = RowGestures(actions, selected, { _, _ -> }, { toggled += it.id }, {}, preview) {}

    private fun message(id: String) =
        MailMessage(
            id,
            MailSender("Grace", "grace@example.org"),
            "Subject",
            "Body",
            ReceivedAt("2026-10-01", "12:00"),
            MailLocation("Inbox", "Ada", "ada", mailboxId = "i", mailboxRole = MailboxRole.Inbox),
            MailAttributes(),
            emailId = id,
        )
}
