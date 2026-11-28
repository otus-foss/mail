package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.BuiltInSlot
import com.otusfoss.mail.feature.folders.domain.CategoryPath
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.NotifyLevel
import com.otusfoss.mail.feature.folders.domain.Relevance
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RulePhase
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.TimeRange
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.minutes

class RuleSetJsonTest {
    private val failed = TextMatch(MatchKind.Regex, "Run [0-9a-f]{7} failed")

    private val arrival =
        MailRule(
            id = "r1",
            rev = 3,
            order = "a",
            condition =
                Condition.AllOf(
                    listOf(
                        Condition.Address(AddressField.From, AddressMatch.Domain("github.com")),
                        Condition.Not(Condition.Header("Subject", failed)),
                        Condition.AnyOf(
                            listOf(
                                Condition.MailingList("ci.example.org"),
                                Condition.KnownSender,
                                Condition.Body(TextMatch(MatchKind.Contains, "build")),
                                Condition.Attachment(type = TextMatch(MatchKind.StartsWith, "image/")),
                                Condition.Size(over = true, bytes = 1_048_576),
                                Condition.SpamScore(5),
                                Condition.When(setOf(DayOfWeek.MONDAY), TimeRange(LocalTime(9, 0), LocalTime(17, 0))),
                            ),
                        ),
                    ),
                ),
            actions =
                listOf(
                    RuleAction.FileInto("M7"),
                    RuleAction.AlsoFile("M8"),
                    RuleAction.MarkRead,
                    RuleAction.Flag,
                    RuleAction.Label("ci"),
                    RuleAction.Forward("me@example.org"),
                ),
        )

    private val phone =
        MailRule(
            id = "r2",
            rev = 1,
            order = "b",
            condition =
                Condition.AnyOf(
                    listOf(
                        Condition.InFolder("M7"),
                        Condition.InCategory(CategoryPath("transactions", "subscription")),
                        Condition.HasRelevance(Relevance.Expected),
                    ),
                ),
            actions =
                listOf(
                    RuleAction.Notify(NotifyLevel.Quiet),
                    RuleAction.PutInCategory(CategoryPath("ci")),
                    RuleAction.RelevantFor.Lasting(10.minutes),
                    RuleAction.Extract("(?<hash>[0-9a-f]{7})"),
                    RuleAction.MuteThread,
                ),
            enabled = false,
            builtIn = BuiltInSlot.Last,
            stop = true,
        )

    private fun line(vararg rules: MailRule) =
        StoredRules(
            rules = rules.map { it.toStored() },
            tombstones = listOf(Tombstone("r0", 4, LocalDate(2026, 11, 27))),
            zone = "+0100",
            sieveHash = "ab12",
        ).toJsonLine()

    @Test
    fun everyConditionAndActionReadsBack() {
        val read = parseRulesJson(line(arrival, phone))
        assertEquals(listOf(arrival, phone), read?.rules?.map { it.rule })
        assertEquals(listOf(RulePhase.Arrival, RulePhase.Phone), read?.rules?.map { it.phase })
        assertEquals(listOf(Tombstone("r0", 4, LocalDate(2026, 11, 27))), read?.tombstones)
        assertEquals("+0100", read?.zone)
        assertEquals("ab12", read?.sieveHash)
    }

    @Test
    fun aRuleWithAnythingUnknownIsKeptUnchangedButNotRead() {
        val text = line(phone)
        val unknownField = text.replace("\"kind\":\"inFolder\"", "\"kind\":\"inFolder\",\"since\":2020")
        val unknownKind = text.replace("\"kind\":\"muteThread\"", "\"kind\":\"snooze\"")
        listOf(unknownField, unknownKind).forEach { changed ->
            val read = parseRulesJson(changed)!!
            val stored = read.rules.single()
            assertNull(stored.rule)
            assertEquals("r2", stored.id)
            assertEquals(RulePhase.Phone, stored.phase)
            assertEquals(changed, read.toJsonLine(), "Written back byte for byte")
        }
    }

    @Test
    fun aRuleThatCouldNotBeSavedIsNotRead() {
        val wrongPhase = line(arrival).replace("\"phase\":\"arrival\"", "\"phase\":\"phone\"")
        assertNull(parseRulesJson(wrongPhase)!!.rules.single().rule)
    }

    @Test
    fun aPhoneRuleWhoseTestMovedToTheServerStillReads() {
        val quiet =
            MailRule("q", 1, "a", Condition.Size(over = true, bytes = 1024), listOf(RuleAction.Notify(NotifyLevel.Off)))
        val saved = line(quiet).replace("\"phase\":\"arrival\"", "\"phase\":\"phone\"")
        assertEquals(quiet, parseRulesJson(saved)!!.rules.single().rule, "Its next save writes the marker")
        val stopped = line(quiet.copy(stop = true)).replace("\"phase\":\"arrival\"", "\"phase\":\"phone\"")
        assertEquals(quiet, parseRulesJson(stopped)!!.rules.single().rule, "Its stop goes")
        val filing = arrival.copy(actions = listOf(RuleAction.FileInto("CI")))
        val wrong = line(filing).replace("\"phase\":\"arrival\"", "\"phase\":\"phone\"")
        assertNull(parseRulesJson(wrong)!!.rules.single().rule, "A filing rule was never a phone rule")
    }

    @Test
    fun aLineThatIsNotARuleListReadsAsNothing() {
        assertNull(parseRulesJson("{oops"))
        assertNull(parseRulesJson("""{"rules": [1]}"""))
        assertNull(parseRulesJson("[]"))
        assertEquals(StoredRules(emptyList()), parseRulesJson("""{"rules": []}"""))
    }
}
