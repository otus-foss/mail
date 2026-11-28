package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RuleDraftTest {
    private val fromJana = Condition.Address(AddressField.From, AddressMatch.Exact("jana@agency.example"))
    private val forward = RuleAction.Forward("me@example.org")
    private val draft = RuleDraft(listOf(fromJana), listOf(forward))

    private fun forwarding(enabled: Boolean = true) =
        MailRule("other", 1, "a", fromJana, listOf(RuleAction.Forward("boss@example.org")), enabled)

    @Test
    fun aSecondForwardPastTheServersLimitIsFlagged() {
        assertNull(draft.forwardNote(emptyList(), maxForwards = 1))
        assertEquals(
            "Your server forwards a mail once at most. When more forwards match, the rest are skipped.",
            draft.forwardNote(listOf(forwarding()), maxForwards = 1),
        )
        assertEquals(
            "Your server forwards a mail 2 times at most. When more forwards match, the rest are skipped.",
            draft.copy(actions = listOf(forward, forward, forward)).forwardNote(emptyList(), maxForwards = 2),
        )
    }

    @Test
    fun offRulesNoLimitAndRulesWithoutForwardsNeedNoNote() {
        assertNull(draft.forwardNote(listOf(forwarding(enabled = false)), maxForwards = 1))
        assertNull(draft.forwardNote(listOf(forwarding(), forwarding()), maxForwards = null))
        assertNull(draft.copy(actions = listOf(RuleAction.Flag)).forwardNote(listOf(forwarding(), forwarding()), 1))
        assertEquals("Your server doesn't forward mail.", draft.forwardNote(emptyList(), maxForwards = 0))
    }
}
