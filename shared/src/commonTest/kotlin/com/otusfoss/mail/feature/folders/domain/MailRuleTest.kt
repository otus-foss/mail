package com.otusfoss.mail.feature.folders.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class MailRuleTest {
    private val fromGithub = Condition.Address(AddressField.From, AddressMatch.Domain("github.com"))
    private val failed = Condition.Header("Subject", TextMatch(MatchKind.Contains, "failed"))

    private fun rule(
        condition: Condition,
        vararg actions: RuleAction,
        stop: Boolean = false,
    ) = MailRule("r1", rev = 1, order = "a", condition = condition, actions = actions.toList(), stop = stop)

    @Test
    fun theActionsDecideThePhase() {
        assertEquals(RulePhase.Arrival, rule(fromGithub, RuleAction.FileInto("CI"), RuleAction.MarkRead).phase)
        assertEquals(RulePhase.Phone, rule(fromGithub, RuleAction.Notify(NotifyLevel.Quiet)).phase)
        assertNull(rule(fromGithub).phase)
    }

    @Test
    fun aRuleThatFitsItsPhaseHasNoProblems() {
        val condition = Condition.AllOf(listOf(fromGithub, Condition.Not(failed)))
        assertEquals(emptyList(), rule(condition, RuleAction.FileInto("CI")).problems)
        assertEquals(
            emptyList(),
            rule(Condition.InFolder("CI"), RuleAction.Notify(NotifyLevel.Off), stop = true).problems,
        )
    }

    @Test
    fun arrivalAndPhoneActionsNeverMix() {
        val mixed = rule(fromGithub, RuleAction.FileInto("CI"), RuleAction.Notify(NotifyLevel.Quiet))
        assertEquals(listOf(RuleProblem.MixedPhases), mixed.problems)
        assertEquals(listOf(RuleProblem.NoActions), rule(fromGithub).problems)
    }

    @Test
    fun aTestMustRunInTheRulesPhase() {
        val body = Condition.Body(TextMatch(MatchKind.Contains, "build failed"))
        val onPhone = rule(Condition.AnyOf(listOf(fromGithub, body)), RuleAction.Notify(NotifyLevel.Off))
        assertEquals(listOf(RuleProblem.NotIn(body, RulePhase.Phone)), onPhone.problems)
        val inFolder = Condition.InFolder("CI")
        assertEquals(
            listOf(RuleProblem.NotIn(inFolder, RulePhase.Arrival)),
            rule(inFolder, RuleAction.FileInto("People")).problems,
        )
        val known = rule(Condition.KnownSender, RuleAction.Notify(NotifyLevel.Off))
        assertEquals(listOf(RuleProblem.NotIn(Condition.KnownSender, RulePhase.Phone)), known.problems)
    }

    @Test
    fun emptyPartsTwoDestinationsAndBadLabelsAreRefused() {
        assertEquals(listOf(RuleProblem.EmptyCondition), rule(Condition.AllOf(emptyList()), RuleAction.Flag).problems)
        assertEquals(listOf(RuleProblem.EmptyCondition), rule(Condition.Attachment(), RuleAction.Flag).problems)
        val twice = rule(fromGithub, RuleAction.FileInto("A"), RuleAction.Spam)
        assertEquals(listOf(RuleProblem.TwoDestinations), twice.problems)
        val labels = rule(fromGithub, RuleAction.Label("to do"), RuleAction.Label("\\Deleted"), RuleAction.Label("ci"))
        assertEquals(listOf(RuleProblem.BadKeyword("to do"), RuleProblem.BadKeyword("\\Deleted")), labels.problems)
    }

    @Test
    fun arrivalRulesCannotStopAndTreesStayShallow() {
        assertEquals(listOf(RuleProblem.StopOnArrival), rule(fromGithub, RuleAction.MarkRead, stop = true).problems)
        val deep = (1..4).fold<Int, Condition>(fromGithub) { inner, _ -> Condition.Not(inner) }
        assertEquals(listOf(RuleProblem.TooDeep), rule(deep, RuleAction.MarkRead).problems)
    }
}
