package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.MatchKind
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.TextField
import com.otusfoss.mail.feature.folders.domain.TextMatch
import com.otusfoss.mail.feature.folders.domain.TextOperator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RulesBlockTest {
    private val support = RuleSupport(setOf("fileinto", "mailboxid"))
    private val target = ArrivalTarget(mapOf("P" to "Clients/Projects", "C" to "Clients"), junkFolderId = null)
    private val jana = RuleCondition.Address(AddressField.From, AddressMatch.Exact("jana@agency.example"))
    private val rule =
        MailRule(
            "r1",
            rev = 1,
            order = "a",
            condition = Condition.Address(AddressField.From, AddressMatch.Domain("github.com")),
            actions = listOf(RuleAction.FileInto("C")),
        )

    private fun block(vararg rules: MailRule): String {
        val sieve = arrivalSieve(rules.toList(), target, support, UTC)
        return encodeRulesBlock(StoredRules(rules.map { it.toStored() }), sieve.lines)
    }

    @Test
    fun aBlockReadsBackUnchanged() {
        val text = block(rule)
        val read = decodeRulesBlock(text)
        assertEquals(listOf(rule), read?.rules?.rules?.map { it.rule })
        assertFalse(read!!.changedElsewhere)
        assertFalse(decodeRulesBlock(text.replace(CRLF, "\n"))!!.changedElsewhere, "Line ends are no edit")
        assertTrue(text.startsWith("$BLOCK_BEGIN$CRLF$NOTE$CRLF$RULES_PREFIX{"), text)
    }

    @Test
    fun anEditToTheSieveCountsAsChangedElsewhere() {
        val edited = block(rule).replace("github.com\"", "gitlab.com\"")
        assertTrue(decodeRulesBlock(edited)!!.changedElsewhere)
        assertNull(decodeRulesBlock(block(rule).replace(RULES_PREFIX, "# otus-rules-v2 ")))
    }

    @Test
    fun v2RulesBecomeOneFilingRulePerFolderInFolderOrder() {
        val subject = RuleCondition.Text(TextField.Subject, TextOperator.StartsWith, "[Acme]", negated = true)
        val v2 =
            RuleBlock(
                listOf(
                    BlockFolder("C", "Clients", listOf(FolderRule(jana), FolderRule(listOf(jana, subject)))),
                    BlockFolder("E", "Empty", emptyList()),
                    BlockFolder("P", "Clients/Projects", listOf(FolderRule(jana))),
                ),
            )
        val janaV3 = Condition.Address(AddressField.From, AddressMatch.Exact("jana@agency.example"))
        val notAcme = Condition.Not(Condition.Header("subject", TextMatch(MatchKind.StartsWith, "[Acme]")))
        assertEquals(
            listOf(
                MailRule(
                    "folder-C",
                    rev = 1,
                    order = "000000",
                    condition = Condition.AnyOf(listOf(janaV3, Condition.AllOf(listOf(janaV3, notAcme)))),
                    actions = listOf(RuleAction.FileInto("C")),
                ),
                MailRule(
                    "folder-P",
                    rev = 1,
                    order = "000001",
                    condition = janaV3,
                    actions = listOf(RuleAction.FileInto("P")),
                ),
            ),
            v2.toMailRules(),
        )
    }

    @Test
    fun migratedRulesFileLikeTheV2Block() {
        val v2 = RuleBlock(listOf(BlockFolder("C", "Clients", listOf(FolderRule(jana)))))
        val before = sieveLines(v2.folders, support, UTC)
        val after = arrivalSieve(v2.toMailRules(), target, support, UTC).lines
        assertEquals(before, after)
    }
}
