package com.otusfoss.mail.feature.folders.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhoneRulesTest {
    private val fromGithub = Condition.Address(AddressField.From, AddressMatch.Domain("github.com"))
    private val body = Condition.Body(TextMatch(MatchKind.Contains, "build failed"))

    private fun facts(
        from: String,
        keywords: Set<String> = emptySet(),
        folders: Set<String> = setOf("inbox"),
    ) = MailFacts(folders, listOf(from), emptyList(), emptyList(), "Run 42", null, keywords)

    private fun rule(
        id: String,
        order: String,
        condition: Condition,
        vararg actions: RuleAction,
    ) = MailRule(id, rev = 1, order = order, condition = condition, actions = actions.toList())

    @Test
    fun theFirstMatchingNotifyRuleDecides() {
        val rules =
            listOf(
                rule("b", "2", fromGithub, RuleAction.Notify(NotifyLevel.Priority)),
                rule("a", "1", fromGithub, RuleAction.FileInto("CI"), RuleAction.Notify(NotifyLevel.Off)),
            )
        assertEquals(NotifyLevel.Off, rules.notifyLevel(facts("ci@github.com")))
        assertNull(rules.notifyLevel(facts("jana@example.org")))
    }

    @Test
    fun aRuleThePhoneCannotCheckFollowsTheServersMarker() {
        val byBody = rule("r1", "1", body, RuleAction.Notify(NotifyLevel.Quiet))
        assertNull(listOf(byBody).notifyLevel(facts("ci@github.com")))
        assertEquals(NotifyLevel.Quiet, listOf(byBody).notifyLevel(facts("ci@github.com", setOf(byBody.marker))))
    }

    @Test
    fun aHeaderThePhoneDoesNotReadAlertsByTheMarker() {
        val reason = Condition.Header("X-GitHub-Reason", TextMatch(MatchKind.Is, "ci_activity"))
        val quiet = rule("folder-M7-0", "1", reason, RuleAction.Notify(NotifyLevel.Quiet))
        assertNull(listOf(quiet).notifyLevel(facts("ci@github.com")))
        val marked = facts("ci@github.com", setOf(quiet.marker.lowercase()))
        assertEquals(NotifyLevel.Quiet, listOf(quiet).notifyLevel(marked), "The server returns the marker in lowercase")
    }

    @Test
    fun aFolderRuleSeesWhereTheServerFiledTheMail() {
        val quietCi = rule("n", "1", Condition.InFolder("CI"), RuleAction.Notify(NotifyLevel.Off))
        assertEquals(NotifyLevel.Off, listOf(quietCi).notifyLevel(facts("x@y.org", folders = setOf("CI"))))
    }
}
