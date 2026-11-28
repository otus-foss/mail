package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.TextMatch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArrivalSieveTest {
    private val support = RuleSupport(setOf("fileinto", "mailboxid", "mailbox", "imap4flags", "copy", "regex"))
    private val target = ArrivalTarget(mapOf("CI" to "CI", "AR" to "Archive", "J" to "Junk Mail"), junkFolderId = "J")
    private val github = Condition.Address(AddressField.From, AddressMatch.Domain("github.com"))
    private val build = Condition.Header("Subject", TextMatch(MatchKind.Regex, "build \\d+"))
    private val list = Condition.MailingList("deals.example")

    private fun rule(
        order: String,
        condition: Condition,
        vararg actions: RuleAction,
        enabled: Boolean = true,
    ) = MailRule(order, rev = 1, order = order, condition = condition, actions = actions.toList(), enabled = enabled)

    @Test
    fun marksComeFirstThenEveryOtherActionInOrder() {
        val rules =
            listOf(
                rule("c", list, RuleAction.Spam),
                rule("a", github, RuleAction.FileInto("CI"), RuleAction.MarkRead),
                rule("b", build, RuleAction.AlsoFile("AR")),
                rule("d", github, RuleAction.Notify(NotifyLevel.Off)),
                rule("e", github, RuleAction.Flag, enabled = false),
            )
        val sieve = arrivalSieve(rules, target, support, UTC)
        val fromGithub = "address :domain :is \"from\" \"github.com\""
        assertEquals(
            listOf(
                "if $fromGithub {",
                "    addflag [\"\\\\Seen\"];",
                "}",
                "if $fromGithub {",
                "    fileinto :mailboxid \"CI\" \"CI\";",
                "    stop;",
                "}",
                "if header :regex \"Subject\" \"[Bb][Uu][Ii][Ll][Dd] [0-9]+\" {",
                "    fileinto :copy :mailboxid \"AR\" \"Archive\";",
                "}",
                "if header :contains \"list-id\" \"<deals.example>\" {",
                "    addflag \"\$junk\";",
                "    fileinto :mailboxid \"J\" \"Junk Mail\";",
                "    stop;",
                "}",
            ),
            sieve.lines,
        )
        assertEquals(listOf("copy", "fileinto", "imap4flags", "mailbox", "mailboxid", "regex"), sieve.extensions)
        assertEquals(emptyList(), sieve.unwritable)
    }

    @Test
    fun aRuleTheServerCannotRunIsLeftOutAndNamed() {
        val body = rule("a", Condition.Body(TextMatch(MatchKind.Contains, "invoice")), RuleAction.FileInto("CI"))
        val notPortable = rule("b", Condition.Header("Subject", TextMatch(MatchKind.Regex, "[^-]")), RuleAction.Flag)
        val noJunk = rule("c", list, RuleAction.Spam)
        val sieve = arrivalSieve(listOf(body, notPortable, noJunk), target.copy(junkFolderId = null), support, UTC)
        assertEquals(listOf("a", "b", "c"), sieve.unwritable)
        assertEquals(emptyList(), sieve.lines)
    }

    @Test
    fun aRuleForADeletedFolderDoesNotStopLaterRules() {
        val gone = rule("a", github, RuleAction.FileInto("gone"))
        val archive = rule("b", github, RuleAction.FileInto("AR"))
        val lines = arrivalSieve(listOf(gone, archive), target, support, UTC).lines
        assertEquals(1, lines.count { it.trim() == "stop;" }, lines.joinToString("\n"))
    }

    @Test
    fun someoneIKnowChecksEveryAddressBookOnTheServer() {
        val withLists = RuleSupport(support.extensions + "extlists")
        val sieve = arrivalSieve(listOf(rule("a", Condition.KnownSender, RuleAction.Flag)), target, withLists, UTC)
        assertEquals("if address :list \"from\" \"urn:ietf:params:sieve:addrbook:default\" {", sieve.lines.first())
        assertEquals(true, "extlists" in sieve.extensions)
        assertEquals(
            listOf("a"),
            arrivalSieve(listOf(rule("a", Condition.KnownSender, RuleAction.Flag)), target, support, UTC).unwritable,
        )
    }

    @Test
    fun theServerMarksMailForAnAlertThePhoneCannotCheck() {
        val body = Condition.Body(TextMatch(MatchKind.Contains, "build failed"))
        val withBody = RuleSupport(support.extensions + "body")
        val sieve = arrivalSieve(listOf(rule("r1", body, RuleAction.Notify(NotifyLevel.Off))), target, withBody, UTC)
        assertEquals("    addflag [\"\$otus-r1\"];", sieve.lines[1])
        assertEquals(listOf("body", "imap4flags"), sieve.extensions)
        assertEquals(
            emptyList(),
            arrivalSieve(listOf(rule("r2", github, RuleAction.Notify(NotifyLevel.Off))), target, support, UTC).lines,
        )
    }

    @Test
    fun withoutMailboxIdRulesFileByPath() {
        val byPath = RuleSupport(setOf("fileinto"))
        val sieve = arrivalSieve(listOf(rule("a", github, RuleAction.FileInto("AR"))), target, byPath, UTC)
        assertEquals("    fileinto \"Archive\";", sieve.lines[1])
        assertEquals(listOf("fileinto"), sieve.extensions)
    }

    @Test
    fun theMarkerIsWrittenInLowercase() {
        val quiet = MailRule("folder-M7-0", 1, "a", list, listOf(RuleAction.Notify(NotifyLevel.Off)))
        val reason = quiet.copy(condition = Condition.Header("X-GitHub-Reason", TextMatch(MatchKind.Is, "ci_activity")))
        assertEquals(emptyList(), arrivalSieve(listOf(quiet), target, support, UTC).lines, "The phone checks the list")
        val sieve = arrivalSieve(listOf(reason), target, support, UTC)
        assertEquals("    addflag [\"${reason.marker}\"];", sieve.lines[1])
        assertTrue(reason.marker.startsWith("\$otus-folder-m7-0-"), reason.marker)
        assertEquals(listOf("imap4flags"), sieve.extensions)
    }
}
