package com.otusfoss.mail.feature.inbox.presentation.actions

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.presentation.MessageReminders
import com.otusfoss.mail.core.messages.presentation.MoveTarget
import com.otusfoss.mail.core.messages.presentation.actions.ActionSubject
import com.otusfoss.mail.core.messages.presentation.actions.offer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReminderOffersTest {
    private val moved = mutableListOf<String>()
    private val putAway = mutableListOf<String>()
    private val asked = mutableListOf<String>()
    private val archive = MoveTarget("archive", listOf("Archive"), shortcut = MailboxRole.Archive)
    private val returned = offerMessage("back")
    private val usual = offerMessage("usual")

    private fun reminders(can: (MailMessage) -> Boolean = { true }) =
        MessageReminders(
            can = can,
            choose = { messages, onChosen ->
                asked += messages.map { it.id }
                onChosen()
            },
            putAway = { message -> { putAway += message.id }.takeIf { message == returned } },
            opened = {},
        )

    @Test
    fun remindMeAsksForATimeAndThenEndsTheSelection() {
        var ended = false
        val actions = offerActions(reminders = reminders { it != usual })
        val offered =
            assertNotNull(
                ActionSubject(actions, listOf(returned, usual), onChosen = { ended = true }).offer(MailAction.RemindMe),
            )
        assertTrue(offered.asks)
        offered.run()
        assertEquals(listOf("back"), asked)
        assertTrue(ended)
        assertNull(ActionSubject(actions, listOf(usual)).offer(MailAction.RemindMe))
        assertNull(ActionSubject(offerActions(), listOf(returned)).offer(MailAction.RemindMe))
    }

    @Test
    fun archiveOnlyPutsAwayMailThatAReminderBroughtBack() {
        val actions =
            offerActions(
                targets = { if (it == usual) listOf(archive) else emptyList() },
                onMove = { message, _ -> moved += message.id },
                reminders = reminders(),
            )
        assertNotNull(ActionSubject(actions, listOf(returned, usual)).offer(MailAction.Archive)).run()
        assertEquals(listOf("back"), putAway)
        assertEquals(listOf("usual"), moved)
    }
}
