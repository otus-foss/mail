package com.otusfoss.mail.feature.folders.presentation

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.FolderRuleRepository
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleOutcome
import com.otusfoss.mail.feature.folders.domain.RuleScriptFacts
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

/** What the rule editor does after it closes: a refused save, a kept edit, a delete, and moved mail. */
@OptIn(ExperimentalCoroutinesApi::class)
class RuleEditorStateTest {
    private class RuleServer(
        var rules: List<MailRule>,
    ) : FolderRuleRepository {
        var refusal: RuleOutcome? = null
        var editedElsewhere = false
        var loadMillis = 0L
        val moves = mutableListOf<Pair<String, FolderRule>>()

        override suspend fun accounts(): List<AccountFolderRules> {
            delay(loadMillis)
            val facts = RuleScriptFacts("S1", "Mine", true, true, editedElsewhere, false, "s1")
            return listOf(
                AccountFolderRules(
                    "a",
                    "Ada",
                    RuleAvailability.Available(RuleSupport(setOf("fileinto"))),
                    emptyMap(),
                    facts,
                    mailRules = rules,
                ),
            )
        }

        override suspend fun saveRules(
            account: AccountFolderRules,
            rules: List<MailRule>,
            replaceEdits: Boolean,
        ): RuleOutcome {
            delay(SAVE_MILLIS)
            return refusal ?: RuleOutcome.Saved.also { this.rules = rules }
        }

        override suspend fun save(
            account: AccountFolderRules,
            rules: Map<String, List<FolderRule>>,
            replaceEdits: Boolean,
        ): RuleOutcome = RuleOutcome.Saved

        override suspend fun existingCount(
            accountId: String,
            folderId: String,
            rule: FolderRule,
        ): Int = 0

        override suspend fun moveExisting(
            accountId: String,
            folderId: String,
            rule: FolderRule,
        ): Int {
            moves += folderId to rule
            return 1
        }
    }

    private val grace = Condition.Address(AddressField.From, AddressMatch.Exact("grace@example.org"))
    private val rule = MailRule("1", 3, "a", grace, listOf(RuleAction.FileInto("r")))
    private val draft = assertNotNull(RuleDraft.of(rule))

    private fun TestScope.editing(server: RuleServer): RuleEditorState {
        val rules = FolderRulesState(server, this)
        rules.refresh()
        advanceUntilIdle()
        return RuleEditorState(rules, ToastState()).also { it.open("a", draft) }
    }

    @Test
    fun aRefusedSaveOpensTheDraftAgainWithTheReason() =
        runTest {
            val server = RuleServer(listOf(rule)).also { it.refusal = RuleOutcome.Failed(RuleFailure.NotFound) }
            val editor = editing(server)
            val changed = draft.copy(actions = listOf(RuleAction.MarkRead))
            editor.open?.draft = changed
            editor.save(assertNotNull(changed.toRule(emptyList())), moveExisting = false)
            assertNull(editor.open, "It closes at once")
            advanceUntilIdle()
            assertEquals(changed, editor.open?.draft)
            assertEquals(editor.rules.notice, assertNotNull(editor.open?.refusal))
        }

    @Test
    fun aRefusedSaveLeavesARuleOpenedMeanwhile() =
        runTest {
            val server = RuleServer(listOf(rule)).also { it.refusal = RuleOutcome.Failed(RuleFailure.NotFound) }
            val editor = editing(server)
            editor.save(rule, moveExisting = false)
            editor.open("a", RuleDraft())
            val other = editor.open
            advanceUntilIdle()
            assertSame(other, editor.open)
        }

    @Test
    fun keepingEditsMadeElsewhereOpensTheDraftAgainAndReplacingThemDoesNot() =
        runTest {
            val server = RuleServer(listOf(rule)).also { it.editedElsewhere = true }
            val editor = editing(server)
            editor.save(rule, moveExisting = false)
            advanceUntilIdle()
            editor.rules.dismissReplace()
            assertEquals(draft, editor.open?.draft)
            assertNull(editor.open?.refusal)

            editor.save(rule.copy(rev = 4), moveExisting = false)
            advanceUntilIdle()
            assertNotNull(editor.rules.replaceRequest).replace()
            advanceUntilIdle()
            assertNull(editor.open)
            assertEquals(4, server.rules.single().rev)
        }

    @Test
    fun undoBringsADeletedRuleBackInItsPlaceEvenWhileTheDeleteStillSaves() =
        runTest {
            val later = rule.copy(id = "2", order = "b")
            val server = RuleServer(listOf(rule, later))
            val editor = editing(server)
            editor.delete()
            // The toast shows once the delete is saved, while the rules still reload.
            editor.restore("a", rule)
            advanceUntilIdle()
            assertEquals(listOf("1", "2"), server.rules.sortedBy { it.order }.map { it.id })
            assertEquals(5, server.rules.first { it.id == "1" }.rev, "The delete's tombstone has rev 4")
        }

    @Test
    fun aDeletedRuleLeavesTheListBeforeTheRulesLoadAgain() =
        runTest {
            val server = RuleServer(listOf(rule))
            val editor = editing(server)
            server.loadMillis = 10_000
            editor.delete()
            advanceTimeBy(SAVE_MILLIS * 2)
            assertEquals(emptyList(), editor.rules.account("a")?.mailRules)
            advanceUntilIdle()
        }

    @Test
    fun aSavedRuleMovesTheMailAlreadyHereOnlyWhenAsked() =
        runTest {
            val server = RuleServer(emptyList())
            val editor = editing(server)
            editor.save(rule, moveExisting = false)
            advanceUntilIdle()
            assertEquals(emptyList(), server.moves)
            editor.open("a", draft)
            editor.save(rule, moveExisting = true)
            advanceUntilIdle()
            assertEquals(listOf("r"), server.moves.map { it.first })
        }

    private companion object {
        const val SAVE_MILLIS = 500L
    }
}
