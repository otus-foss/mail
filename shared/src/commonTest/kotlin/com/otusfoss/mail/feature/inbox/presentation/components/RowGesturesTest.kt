package com.otusfoss.mail.feature.inbox.presentation.components

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAttributes
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RowGesturesTest {
    private val first = message("first")
    private val second = message("second")
    private val other = message("other")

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

    private fun gestures(selected: List<MailMessage>) = RowGestures(null, selected, { _, _ -> }, {}, {}, {})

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
