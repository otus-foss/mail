package com.otusfoss.mail.app

import com.otusfoss.mail.app.ReplyingSieveServer.Companion.REPLY
import com.otusfoss.mail.app.ReplyingSieveServer.Companion.RULES
import com.otusfoss.mail.app.ReplyingSieveServer.Companion.text
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.folders.data.MANAGED_INCLUDE
import com.otusfoss.mail.feature.folders.data.RuleScripts
import com.otusfoss.mail.feature.folders.data.SieveRulesBesideReply
import com.otusfoss.mail.feature.folders.data.StoredRules
import com.otusfoss.mail.feature.folders.data.encodeRulesBlock
import com.otusfoss.mail.feature.outofoffice.data.JmapOutOfOfficeRepository
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Turning a reply on and off beside folder rules, on a server that runs one script at a time. */
class OutOfOfficeRulesTest {
    private val server = ReplyingSieveServer()
    private val off = OutOfOfficeReply(message = "I'm away")
    private val on = off.copy(enabled = true)
    private val plainRules = encodeRulesBlock(StoredRules(emptyList()), emptyList())
    private val preparedRules = encodeRulesBlock(StoredRules(emptyList()), listOf(MANAGED_INCLUDE))

    private fun repository(): JmapOutOfOfficeRepository {
        val scripts = RuleScripts(Mailboxes(InMemoryMailCache())) { "+0000" }
        return JmapOutOfOfficeRepository(server.connections(), SieveRulesBesideReply(scripts)) { TimeZone.UTC }
    }

    private suspend fun turnOn(): Boolean = repository().save("ada", off, on)

    @Test
    fun theRulesIncludeTheReplyBeforeItTurnsOn() =
        runTest {
            server.addRules(plainRules)
            assertTrue(turnOn())
            assertEquals(listOf("store rules", "reply on"), server.changes)
            assertTrue(MANAGED_INCLUDE in server.scripts.getValue(RULES).text)
            assertEquals(RULES, server.running)
        }

    @Test
    fun rulesThatIncludeTheReplyAreNotWrittenAgain() =
        runTest {
            server.addRules(preparedRules)
            assertTrue(turnOn())
            assertTrue(repository().save("ada", on, off))
            assertTrue(turnOn())
            assertEquals(listOf("reply on", "reply off", "reply on"), server.changes)
            assertEquals(RULES, server.running)
        }

    @Test
    fun aHandWrittenScriptKeepsItsTextAndGetsTheInclude() =
        runTest {
            val own = "if header :is \"x-spam\" \"yes\" { discard; }\r\n"
            server.addRules(own)
            assertTrue(turnOn())
            assertTrue(own in server.scripts.getValue(RULES).text)
            assertEquals(RULES, server.running)
        }

    @Test
    fun rulesThatStopAnywayAreStartedAgain() =
        runTest {
            server.addRules(preparedRules)
            server.stopsAnyway = 1
            assertTrue(turnOn())
            assertEquals(listOf("reply on", "run rules"), server.changes)
            assertEquals(RULES, server.running)
        }

    @Test
    fun aScriptAnotherAppStartedMeanwhileKeepsRunning() =
        runTest {
            server.addRules(plainRules)
            server.afterReplyOn = {
                server.scripts["theirs"] = ReplyingSieveServer.Script("Theirs", "keep;")
                server.running = "theirs"
            }

            assertFalse(turnOn())

            assertEquals("theirs", server.running)
            assertEquals(listOf("store rules", "reply on", "reply off"), server.changes)
        }

    @Test
    fun whenTheRulesCannotRunBesideTheReplyItIsTurnedOffAndTheyStartAgain() =
        runTest {
            server.addRules(plainRules)
            server.replyScript = "vacation"
            assertFalse(turnOn())
            assertEquals(listOf("store rules", "reply on", "reply off", "run rules"), server.changes)
            assertEquals("false", server.text("isEnabled"))
            assertEquals(RULES, server.running)
        }

    @Test
    fun rulesChangedMeanwhileOrByAnotherAppKeepTheReplyOff() =
        runTest {
            server.addRules(plainRules)
            server.beforeStore = server::changedElsewhere
            assertFalse(turnOn())
            assertTrue(server.changes.isEmpty(), "${server.changes}")

            server.beforeStore = {}
            server.addRules(plainRules.replace("# END", "keep;\r\n# END"))
            val edited = server.scripts.getValue(RULES).text
            assertFalse(turnOn())
            assertEquals(edited, server.scripts.getValue(RULES).text)
            assertTrue(server.changes.isEmpty(), "${server.changes}")
        }

    @Test
    fun rulesFromANewerMailKeepTheReplyOff() =
        runTest {
            server.addRules(plainRules.replace("otus-rules-v3", "otus-rules-v9"))
            val newer = server.scripts.getValue(RULES).text
            assertFalse(turnOn())
            assertEquals(newer, server.scripts.getValue(RULES).text)
            assertTrue(server.changes.isEmpty(), "${server.changes}")
        }

    @Test
    fun aRefusedReplyLeavesTheRulesRunning() =
        runTest {
            server.addRules(plainRules)
            server.refusesReply = true
            assertFalse(turnOn())
            assertEquals(listOf("store rules"), server.changes)
            assertEquals(RULES, server.running)
        }

    @Test
    fun aServerThatCannotRunBothNeverGetsTheReply() =
        runTest {
            server.addRules(plainRules)
            server.extensions = listOf("fileinto")
            assertFalse(repository().keepsRules("ada"))
            assertFalse(turnOn())
            assertTrue(server.changes.isEmpty(), "${server.changes}")

            server.extensions = listOf("fileinto", "include")
            assertTrue(repository().keepsRules("ada"))
            server.scripts[REPLY] = ReplyingSieveServer.Script("vacation", "")
            assertFalse(repository().keepsRules("ada"), "The older vacation script cannot be included")
        }

    @Test
    fun withoutRulesOrSieveOnlyTheReplyIsWritten() =
        runTest {
            assertTrue(repository().keepsRules("ada"))
            assertTrue(turnOn())
            server.extensions = null
            assertTrue(repository().keepsRules("ada"))
            assertTrue(repository().save("ada", on, on.copy(message = "Back soon")))
            assertEquals(listOf("reply on", "reply on"), server.changes)
        }

    @Test
    fun accountsWithoutAutomaticRepliesAreLeftOut() =
        runTest {
            assertEquals(OutOfOfficeReply(), repository().replies().single().reply)
            server.canReply = false
            assertTrue(repository().replies().isEmpty())
        }
}
