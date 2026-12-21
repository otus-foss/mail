package com.otusfoss.mail.feature.folders.domain

import com.otusfoss.mail.core.mailbox.AccountFolders
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.BlockOutcome
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.feature.folders.presentation.FakeFolders
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RuleSenderBlocksTest {
    /** One account with an [agencyRule]. Like the real repository, it replaces edits made elsewhere only when asked. */
    private class Rules(
        changedElsewhere: Boolean,
    ) : FolderRuleRepository {
        val saves = mutableListOf<Pair<Map<String, List<FolderRule>>, Boolean>>()
        private val facts = RuleScriptFacts("S1", "Mine", true, true, changedElsewhere, false, "s1")
        private val account =
            AccountFolderRules(
                "ada",
                "Ada",
                RuleAvailability.Available(RuleSupport(setOf("fileinto"))),
                mapOf("P" to listOf(agencyRule)),
                facts,
            )

        override suspend fun accounts() = listOf(account)

        override suspend fun save(
            account: AccountFolderRules,
            rules: Map<String, List<FolderRule>>,
            replaceEdits: Boolean,
        ): RuleOutcome {
            saves += rules to replaceEdits
            return if (account.changedElsewhere && !replaceEdits) RuleOutcome.EditedElsewhere else RuleOutcome.Saved
        }

        override suspend fun saveRules(
            account: AccountFolderRules,
            rules: List<MailRule>,
            replaceEdits: Boolean,
        ): RuleOutcome = error("Block sender saves folder rules")

        override suspend fun existingCount(
            accountId: String,
            folderId: String,
            rule: FolderRule,
        ): Int? = null

        override suspend fun moveExisting(
            accountId: String,
            folderId: String,
            rule: FolderRule,
        ): Int? = null
    }

    private val junk = AccountFolders("ada", "Ada", listOf(MailFolder("ada", "J", "Junk", role = MailboxRole.Junk)))

    private fun blocks(rules: Rules) = RuleSenderBlocks(rules, FakeFolders(listOf(junk)))

    private fun message(address: String) =
        MailMessage(
            "m",
            MailSender("Boss", address),
            "Subject",
            "Body",
            ReceivedAt("2026-11-30", "12:00"),
            MailLocation("Inbox", "Ada", "ada"),
        )

    @Test
    fun aSenderIsBlockedWithAJunkRuleBesideTheOtherRules() =
        runTest {
            val rules = Rules(changedElsewhere = false)
            assertEquals(BlockOutcome.Blocked, blocks(rules).block(message("boss@corp.example")))
            val boss = FolderRule(RuleCondition.Address(AddressField.From, AddressMatch.Exact("boss@corp.example")))
            assertEquals(listOf(mapOf("P" to listOf(agencyRule), "J" to listOf(boss)) to false), rules.saves)
        }

    @Test
    fun rulesEditedElsewhereAreNeverReplacedByBlockSender() =
        runTest {
            val rules = Rules(changedElsewhere = true)
            assertEquals(BlockOutcome.EditedElsewhere, blocks(rules).block(message("boss@corp.example")))
            assertTrue(rules.saves.none { (_, replacing) -> replacing }, "Only the folder page may replace edits")
        }

    @Test
    fun anAddressTheServerWouldExpandIsNotBlocked() =
        runTest {
            listOf("boss\${1}@corp.example", "\${hex:62}oss@\${hex:63}orp.example").forEach { address ->
                val rules = Rules(changedElsewhere = false)
                assertEquals(BlockOutcome.UnusableAddress, blocks(rules).block(message(address)), address)
                assertTrue(rules.saves.isEmpty(), address)
            }
        }

    private companion object {
        val agencyRule = FolderRule(RuleCondition.Address(AddressField.From, AddressMatch.Domain("agency.example")))
    }
}
