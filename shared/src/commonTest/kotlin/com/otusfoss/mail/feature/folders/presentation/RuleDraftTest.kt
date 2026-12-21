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

    private fun forwarding() = MailRule("other", 1, "a", fromJana, listOf(RuleAction.Forward("boss@example.org")))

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
    fun noLimitAndRulesWithoutForwardsNeedNoNote() {
        assertNull(draft.forwardNote(listOf(forwarding(), forwarding()), maxForwards = null))
        assertNull(draft.copy(actions = listOf(RuleAction.Flag)).forwardNote(listOf(forwarding(), forwarding()), 1))
        assertEquals("Your server doesn't forward mail.", draft.forwardNote(emptyList(), maxForwards = 0))
    }

    @Test
    fun aNewGroupTakesTheOtherMatchAndJoinsTheRule() {
        val grouped = draft.with(ConditionAt(-1, group = -1), fromGrace).with(ConditionAt(-1, group = 1), fromAda)
        assertEquals(Condition.AllOf(listOf(fromJana, Condition.AnyOf(listOf(fromGrace, fromAda)))), grouped.condition)
        assertEquals(fromAda, grouped.conditionAt(ConditionAt(1, group = 1)))
        assertEquals(grouped, RuleDraft.of(grouped.toRule(emptyList())!!)?.copy(base = null))
    }

    @Test
    fun aGroupOfOneSavesAsItsTestAndAnEmptyGroupGoes() {
        val grouped = draft.with(ConditionAt(-1, group = -1), fromGrace)
        assertEquals(Condition.AllOf(listOf(fromJana, fromGrace)), grouped.condition)
        assertEquals(draft, grouped.without(ConditionAt(0, group = 1)))
    }

    @Test
    fun aGroupSwitchesBetweenAllAndAny() {
        val grouped = draft.with(ConditionAt(-1, group = -1), fromGrace).with(ConditionAt(-1, group = 1), fromAda)
        assertEquals(Condition.AllOf(listOf(fromGrace, fromAda)), grouped.withGroupAny(1, any = false).conditions[1])
    }

    @Test
    fun groupsInsideGroupsStayOnTheFolderPage() {
        val deep =
            Condition.AnyOf(
                listOf(fromJana, Condition.AllOf(listOf(fromAda, Condition.AnyOf(listOf(fromGrace, fromJana))))),
            )
        assertNull(RuleDraft.of(MailRule("deep", 1, "a", deep, listOf(forward))))
    }

    private companion object {
        val fromGrace = Condition.Address(AddressField.From, AddressMatch.Exact("grace@example.org"))
        val fromAda = Condition.Address(AddressField.From, AddressMatch.Exact("ada@example.org"))
    }
}
