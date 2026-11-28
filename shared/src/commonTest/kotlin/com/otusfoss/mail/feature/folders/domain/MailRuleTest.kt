package com.otusfoss.mail.feature.folders.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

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
    fun markersAreLowercaseAsServersReturnKeywordsAndNeverShared() {
        val quiet = rule(fromGithub, RuleAction.Notify(NotifyLevel.Off))

        fun marker(id: String) = quiet.copy(id = id).marker
        assertEquals("\$otus-rule-k3x9", marker("rule-k3x9"))
        val migrated = marker("folder-M7-0")
        assertTrue(migrated.startsWith("\$otus-folder-m7-0-"), migrated)
        assertEquals(migrated.lowercase(), migrated)
        assertNotEquals(marker("folder-m7-0"), migrated, "Folder ids differ by case on some servers")
        val long = "folder-" + "4f1c2b9e-0d3a-4c55-9a7e-2b8d1f6c3e10"
        assertNotEquals(marker("$long-0"), marker("$long-1"), "A long id is not cut down to the same marker")
        assertTrue(marker("$long-1").length <= 46)
    }

    @Test
    fun onlyTheSubjectAndAddressesAreCheckedOnThePhone() {
        val onPhone = listOf(failed, fromGithub, Condition.MailingList("ci.example.org"))
        onPhone.forEach { assertEquals(false, rule(it, RuleAction.Notify(NotifyLevel.Off)).phoneUsesMarker, "$it") }
        listOf(
            Condition.Header("X-GitHub-Reason", TextMatch(MatchKind.Is, "ci_activity")),
            Condition.Attachment(name = TextMatch(MatchKind.Wildcard, "*.pdf")),
            Condition.Size(over = true, bytes = 1024),
            Condition.When(emptySet()),
        ).forEach { assertEquals(true, rule(it, RuleAction.Notify(NotifyLevel.Off)).phoneUsesMarker, "$it") }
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
