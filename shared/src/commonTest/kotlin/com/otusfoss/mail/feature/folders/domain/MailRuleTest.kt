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
    fun mailActionsRunOnTheServerAndAlertsOnThePhone() {
        val filing = rule(fromGithub, RuleAction.FileInto("CI"), RuleAction.MarkRead)
        assertEquals(true, filing.hasServerPart)
        assertEquals(false, filing.hasPhoneActions)
        val quiet = rule(fromGithub, RuleAction.Notify(NotifyLevel.Quiet))
        assertEquals(RulePhase.Phone, quiet.phase)
        assertEquals(false, quiet.phoneUsesMarker)
        assertNull(rule(fromGithub).phase)
    }

    @Test
    fun oneRuleCanFileAndQuietTheSameMail() {
        val mixed = rule(fromGithub, RuleAction.FileInto("CI"), RuleAction.Notify(NotifyLevel.Off))
        assertEquals(emptyList(), mixed.problems)
        assertEquals(RulePhase.Arrival, mixed.phase, "Stored as a server rule, so older readers keep its Sieve")
        assertEquals(listOf(RuleProblem.NoActions), rule(fromGithub).problems)
    }

    @Test
    fun theServerMarksMailForAlertsThePhoneCannotCheck() {
        val body = Condition.Body(TextMatch(MatchKind.Contains, "build failed"))
        val byBody = rule(Condition.AnyOf(listOf(fromGithub, body)), RuleAction.Notify(NotifyLevel.Off))
        assertEquals(emptyList(), byBody.problems)
        assertEquals(true, byBody.phoneUsesMarker)
        assertEquals("\$otus-r1", byBody.marker)
        assertEquals(true, rule(Condition.KnownSender, RuleAction.Notify(NotifyLevel.Off)).phoneUsesMarker)
    }

    @Test
    fun aTestTheServerCannotRunNeverReachesIt() {
        val inFolder = Condition.InFolder("CI")
        assertEquals(emptyList(), rule(inFolder, RuleAction.Notify(NotifyLevel.Off)).problems)
        assertEquals(
            listOf(RuleProblem.NotIn(inFolder, RulePhase.Arrival)),
            rule(inFolder, RuleAction.FileInto("People")).problems,
        )
        val body = Condition.Body(TextMatch(MatchKind.Contains, "x"))
        val neither = rule(Condition.AllOf(listOf(inFolder, body)), RuleAction.Notify(NotifyLevel.Off))
        assertEquals(listOf(RuleProblem.NotIn(inFolder, RulePhase.Arrival)), neither.problems)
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
    fun serverRulesCannotStopAndTreesStayShallow() {
        assertEquals(listOf(RuleProblem.StopOnArrival), rule(fromGithub, RuleAction.MarkRead, stop = true).problems)
        val deep = (1..4).fold<Int, Condition>(fromGithub) { inner, _ -> Condition.Not(inner) }
        assertEquals(listOf(RuleProblem.TooDeep), rule(deep, RuleAction.MarkRead).problems)
    }
}
