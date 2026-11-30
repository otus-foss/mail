package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.HeaderOperator
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import com.otusfoss.mail.feature.folders.domain.TextField
import com.otusfoss.mail.feature.folders.domain.TextOperator
import com.otusfoss.mail.feature.folders.domain.isWritable
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Sieve expands `${…}` in strings and has no escape for it, so the writer refuses such text (audit SIEVE-1). */
class ExpandingRuleTextTest {
    private val support = RuleSupport(setOf("fileinto", "mailbox", "mailboxid"))

    private val hostile =
        listOf(
            "boss\${1}@corp.example",
            "\${hex:62}\${hex:6f}\${hex:73}\${hex:73}@\${hex:63}orp.example",
            "\${unicode:0062}oss@corp.example",
            "boss\${name}@corp.example",
            "boss$\\{1}@corp.example",
            "boss$\u0007{1}@corp.example",
        )

    private fun folder(
        condition: RuleCondition,
        path: String = "Junk",
    ) = BlockFolder("F", path, listOf(FolderRule(condition)))

    private fun write(folder: BlockFolder) = encodeBlock(RuleBlock(listOf(folder)), support)

    private fun from(match: AddressMatch) = RuleCondition.Address(AddressField.From, match)

    @Test
    fun anAddressTheServerWouldExpandIsNeverWritten() {
        hostile.forEach { address ->
            listOf(
                from(AddressMatch.Exact(address)),
                from(AddressMatch.Domain(address)),
                RuleCondition.Text(TextField.Subject, TextOperator.StartsWith, address),
            ).forEach { condition ->
                assertFalse(condition.isWritable, "$condition")
                assertFailsWith<UnwritableRuleText>("$condition") { write(folder(condition)) }
            }
        }
    }

    @Test
    fun everyKindOfTextIsChecked() {
        val wildcard = "\${hex:2a}"
        listOf(
            from(AddressMatch.Domain("corp\${hex:2e}example")),
            RuleCondition.Text(TextField.Subject, TextOperator.StartsWith, wildcard),
            RuleCondition.Text(TextField.Subject, TextOperator.Matches, wildcard),
            RuleCondition.Text(TextField.Body, TextOperator.Contains, wildcard),
            RuleCondition.Header("X-\${1}", HeaderOperator.Is, "yes"),
            RuleCondition.Header("X-Project", HeaderOperator.Contains, wildcard),
            RuleCondition.MailingList("list.\${hex:2a}"),
        ).forEach { condition ->
            assertFalse(condition.isWritable, "$condition")
            assertFailsWith<UnwritableRuleText>("$condition") { write(folder(condition)) }
        }
        val plain = from(AddressMatch.Exact("jana@website-agency.example"))
        assertFailsWith<UnwritableRuleText>("A folder path is a string too") { write(folder(plain, "Junk\${1}")) }
    }

    @Test
    fun aNormalAddressIsWrittenAsBefore() {
        val exact = from(AddressMatch.Exact("jana@website-agency.example"))
        val lines = write(BlockFolder("M7", "Clients/Projects", listOf(FolderRule(exact)))).split("\r\n")
        assertEquals(
            listOf(
                """if address :all :is "from" "jana@website-agency.example" {""",
                """    fileinto :mailboxid "M7" "Clients/Projects";""",
                "    stop;",
                "}",
                "# END otus-rules",
                "",
            ),
            lines.drop(3),
        )
        val dollar = from(AddressMatch.Exact("price\$5{x}@shop.example"))
        assertTrue(dollar.isWritable, "A dollar sign not followed by a brace expands nothing")
        assertTrue(""""price${'$'}5{x}@shop.example"""" in write(folder(dollar)))
    }

    @Test
    fun aStoredRuleTheServerWouldExpandIsReadAsItIsAndNeverRewritten() {
        val text = write(folder(from(AddressMatch.Exact("boss@corp.example"))))
        val stored = text.replace("boss@corp.example", "boss\${1}@corp.example")
        val read = decodeBlock(stored, support)
        val rule =
            read.block.folders
                .single()
                .rules
        assertEquals(listOf(FolderRule(from(AddressMatch.Exact("boss\${1}@corp.example")))), rule)
        assertTrue(read.changedElsewhere, "The app cannot write this block again, so it does not claim it as its own")
    }
}
