package com.otusfoss.mail.feature.compose.presentation

import com.otusfoss.mail.core.messages.domain.MailSender
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ComposeRecipientsTest {
    private val ada = MailSender("Ada", "ada@example.com")
    private val grace = MailSender("Grace Hopper", "grace@example.com")
    private var line = emptyList<MailSender>()
    private val focus = HeaderFocus()

    private fun TestScope.recipients() =
        ComposeRecipients(
            { _, query -> listOf(ada, grace).filter { query in it.name.lowercase() || query in it.address } },
            backgroundScope,
            focus,
            accountId = { "a1" },
            people = { line },
            change = { _, people -> line = people },
        )

    @Test
    fun aCommaOrNextTurnsTypedAddressesIntoChipsAndKeepsTextThatIsNotOne() =
        runTest {
            val recipients = recipients()
            recipients.type(RecipientField.To, "Ada <ada@example.com>,")
            assertEquals(listOf(ada), line)
            assertEquals("", recipients.typed.getValue(RecipientField.To))
            recipients.type(RecipientField.To, "grac")
            recipients.commit(RecipientField.To)
            assertEquals("grac", recipients.typed.getValue(RecipientField.To))
        }

    @Test
    fun tappingAChipTakesItBackToEditAndBackspaceRemovesTheLast() =
        runTest {
            val recipients = recipients()
            line = listOf(ada, grace)
            recipients.edit(RecipientField.To, 0)
            assertEquals(listOf(grace), line)
            assertEquals("Ada <ada@example.com>", recipients.typed.getValue(RecipientField.To))
            assertEquals(RecipientField.To, focus.next, "The cursor follows, so typing changes the address")
            recipients.removeLast(RecipientField.To)
            assertEquals(emptyList(), line)
        }

    @Test
    fun tappingAnotherChipKeepsTheOneBeingEditedAndWhatWasTyped() =
        runTest {
            val recipients = recipients()
            line = listOf(ada, grace)
            recipients.edit(RecipientField.To, 0)
            recipients.edit(RecipientField.To, 0)
            assertEquals(listOf(ada), line, "Ada is a chip again")
            assertEquals("Grace Hopper <grace@example.com>", recipients.typed.getValue(RecipientField.To))

            recipients.type(RecipientField.To, "bob")
            recipients.edit(RecipientField.To, 0)
            assertEquals("bob, Ada <ada@example.com>", recipients.typed.getValue(RecipientField.To))
        }

    @Test
    fun textThatIsNoAddressStopsSendAndGetsTheCursor() =
        runTest {
            val recipients = recipients()
            recipients.type(RecipientField.To, "ada@example.com")
            recipients.type(RecipientField.Cc, "grac")
            assertFalse(recipients.finish())
            assertEquals(RecipientField.Cc, focus.next)
            assertEquals(listOf("ada@example.com"), line.map { it.address })

            recipients.type(RecipientField.Cc, "")
            assertTrue(recipients.finish())
        }

    @Test
    fun aLineIsUnfinishedOnceTheUserLeavesItAndUntilTheyTypeAgain() =
        runTest {
            val recipients = recipients()
            recipients.type(RecipientField.To, "mara@")
            assertEquals(emptySet(), recipients.unfinished, "Nobody is told off while typing")
            recipients.commit(RecipientField.To)
            assertEquals(setOf(RecipientField.To), recipients.unfinished)
            recipients.type(RecipientField.To, "mara@example.com")
            assertEquals(emptySet(), recipients.unfinished)
            recipients.commit(RecipientField.To)
            assertEquals(emptySet(), recipients.unfinished)
        }

    @Test
    fun suggestionsLeaveOutPeopleAlreadyOnTheLine() =
        runTest {
            val recipients = recipients()
            line = listOf(ada)
            recipients.type(RecipientField.Cc, "a")
            advanceTimeBy(SUGGEST_WAIT)
            runCurrent()
            assertEquals(listOf(grace), recipients.suggestions.people(RecipientField.Cc))
            assertEquals(emptyList(), recipients.suggestions.people(RecipientField.To))
            recipients.choose(RecipientField.Cc, grace)
            assertEquals(listOf(ada, grace), line)
            assertEquals(emptyList(), recipients.suggestions.people(RecipientField.Cc))
        }

    private companion object {
        const val SUGGEST_WAIT = 300L
    }
}
