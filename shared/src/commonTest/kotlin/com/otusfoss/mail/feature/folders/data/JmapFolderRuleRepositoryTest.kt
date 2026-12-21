package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.AddressField
import com.otusfoss.mail.feature.folders.domain.AddressMatch
import com.otusfoss.mail.feature.folders.domain.Condition
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.MailRule
import com.otusfoss.mail.feature.folders.domain.RuleAction
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleCheck
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleOutcome
import com.otusfoss.mail.feature.folders.domain.RuleSupport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class JmapFolderRuleRepositoryTest {
    private val fromJana =
        FolderRule(RuleCondition.Address(AddressField.From, AddressMatch.Exact("jana@agency.example")))
    private val handWritten = "require \"vacation\";\nif header :is \"x-spam\" \"yes\" { discard; }\n"
    private val server = FakeSieveServer()

    @Test
    fun serversWithoutSieveOrFileintoHaveNoRulesRow() =
        runTest {
            val noSieve = server.repository(server.session(sieve = false)).accounts().single()
            assertEquals(RuleAvailability.RulesUnavailable, noSieve.availability)
            val noFiling = server.repository(server.session(extensions = """["body"]""")).accounts().single()
            assertEquals(RuleAvailability.RulesUnavailable, noFiling.availability)
            assertTrue(server.calls.isEmpty(), "Nothing is asked of a server that cannot run rules")
        }

    @Test
    fun theFirstSaveCreatesValidatesAndActivatesOtusMail() =
        runTest {
            val repository = server.repository()
            val account = repository.accounts().single()
            assertEquals(null, account.script?.scriptId)
            assertEquals(RuleOutcome.Saved, repository.save(account, mapOf("P" to listOf(fromJana))))
            assertTrue(server.uploaded.startsWith("$REQUIRE\r\n# BEGIN otus-rules\r\n"), server.uploaded)
            assertTrue("""fileinto :mailboxid "P" "Clients/Projects";""" in server.uploaded, server.uploaded)
            val methods = server.calls.map { Regex("\"(SieveScript/\\w+|Mailbox/get)\"").find(it)?.groupValues?.get(1) }
            assertEquals(listOf("SieveScript/validate", "SieveScript/set"), methods.takeLast(2))
            val set = server.calls.last()
            listOf(
                "\"create\":{\"rules\":{\"name\":\"Otus Mail\",\"blobId\":\"U1\"}}",
                "\"ifInState\":\"s1\"",
                "\"onSuccessActivateScript\":\"#rules\"",
            ).forEach { assertTrue(it in set, set) }
        }

    @Test
    fun aHandWrittenActiveScriptGetsTheBlockAndKeepsEverythingElse() =
        runTest {
            val scripts = """[{"id": "S1", "name": "Mine", "blobId": "B1", "isActive": true}]"""
            val updated = """{"newState": "s2", "updated": {"S1": null}}"""
            val repository = server.repository(scripts = scripts, stored = handWritten, set = server.setReply(updated))
            val account = repository.accounts().single()
            assertEquals("Mine", account.script?.scriptName)
            assertFalse(account.script?.hasBlock == true)
            assertEquals(RuleOutcome.Saved, repository.save(account, mapOf("P" to listOf(fromJana))))
            val block = blockText(server.uploaded).orEmpty()
            assertEquals(handWritten, server.uploaded.replace(block, "").replace("$REQUIRE\r\n", ""))
            assertTrue(server.uploaded.startsWith("require \"vacation\";\n$REQUIRE\r\nif header"), server.uploaded)
            assertTrue(server.uploaded.endsWith(block), "The block goes last, so the script's own rules run first")
            val set = server.calls.last()
            assertTrue("\"update\":{\"S1\":{\"blobId\":\"U1\"}}" in set && "onSuccessActivateScript" !in set, set)
        }

    @Test
    fun savedRulesLoadBackInFolderOrder() =
        runTest {
            val block =
                RuleBlock(listOf(BlockFolder("P", "x", listOf(fromJana)), BlockFolder("C", "y", listOf(fromJana))))
            val stored = handWritten + encodeBlock(block, support)
            val scripts = """[{"id": "S1", "name": "Mine", "blobId": "B1", "isActive": true}]"""
            val account = server.repository(scripts = scripts, stored = stored).accounts().single()
            assertEquals(listOf("C", "P"), account.rules.keys.toList(), "Clients comes before its subfolder")
            assertTrue(account.script?.hasBlock == true)
            assertFalse(account.changedElsewhere)
        }

    @Test
    fun aRefusedScriptKeepsTheOldOneAndSaysWhy() =
        runTest {
            val error = """{"type": "invalidSieve", "description": "line 3: unknown test"}"""
            val refusing = server.repository(validation = error)
            val outcome = refusing.save(refusing.accounts().single(), mapOf("P" to listOf(fromJana)))
            assertEquals(RuleOutcome.Failed(RuleFailure.Invalid, "line 3: unknown test"), outcome)
            assertFalse(server.calls.any { "SieveScript/set" in it }, "Nothing replaces the running script")
        }

    @Test
    fun aChangeMadeElsewhereIsRefused() =
        runTest {
            val repository = server.repository()
            val loaded = repository.accounts().single()
            val stale = loaded.copy(script = loaded.script?.copy(state = "s0"))
            assertEquals(RuleOutcome.Failed(RuleFailure.ChangedElsewhere), repository.save(stale, emptyMap()))
            assertEquals("", server.uploaded, "Nothing is uploaded")
            // A change between the read and the write fails ifInState.
            val conflicting = server.repository(set = """["error", {"type": "stateMismatch"}, "c0"]""")
            assertEquals(
                RuleOutcome.Failed(RuleFailure.ChangedElsewhere),
                conflicting.save(conflicting.accounts().single(), mapOf("P" to listOf(fromJana))),
            )
        }

    @Test
    fun withoutMailboxIdRulesFileByThePath() =
        runTest {
            val repository = server.repository(server.session(extensions = """["fileinto"]"""))
            val account = repository.accounts().single()
            assertEquals(RuleSupport(setOf("fileinto")), account.support)
            repository.save(account, mapOf("P" to listOf(fromJana)))
            assertTrue("""    fileinto "Clients/Projects";""" in server.uploaded, server.uploaded)
        }

    @Test
    fun anActiveVacationReplyBlocksRules() =
        runTest {
            val scripts = """[{"id": "S4", "name": "vacation", "blobId": "B1", "isActive": true}]"""
            val account = server.repository(scripts = scripts).accounts().single()
            assertEquals(RuleAvailability.Failed(RuleFailure.VacationActive), account.availability)
            assertNull(account.script)
        }

    @Test
    fun rulesANewerVersionSavedAreNeverReplaced() =
        runTest {
            val block = encodeBlock(RuleBlock(listOf(BlockFolder("P", "x", listOf(fromJana)))), support)
            val stored = handWritten + block.replace("# otus-rules-v2 {", "# otus-rules-v4 {")
            val scripts = """[{"id": "S1", "name": "Mine", "blobId": "B1", "isActive": true}]"""
            val repository = server.repository(scripts = scripts, stored = stored)
            val account = repository.accounts().single()
            assertEquals(RuleAvailability.Failed(RuleFailure.NewerVersion), account.availability)
            val cached = account.copy(availability = RuleAvailability.Available(support))
            val outcome = repository.save(cached, mapOf("P" to listOf(fromJana)))
            assertEquals(RuleOutcome.Failed(RuleFailure.NewerVersion), outcome, "A cached copy cannot save either")
            assertFalse(server.calls.any { "SieveScript/set" in it })
        }

    @Test
    fun rulesEditedElsewhereAreKeptUnlessTheSaveSaysToReplaceThem() =
        runTest {
            val edited = encodeBlock(RuleBlock(listOf(BlockFolder("P", "x", listOf(fromJana)))), support)
            val stored = handWritten + edited.replace("\"jana@agency.example\" {", "\"grace@agency.example\" {")
            val scripts = """[{"id": "S1", "name": "Mine", "blobId": "B1", "isActive": true}]"""
            val updated = server.setReply("""{"newState": "s2", "updated": {"S1": null}}""")
            val repository = server.repository(scripts = scripts, stored = stored, set = updated)
            val account = repository.accounts().single()
            assertTrue(account.changedElsewhere)
            val junk = mapOf("I" to listOf(fromJana)) + account.rules
            assertEquals(RuleOutcome.EditedElsewhere, repository.save(account, junk))
            assertEquals("", server.uploaded, "Nothing is uploaded")
            assertFalse(server.calls.any { "SieveScript/set" in it })
            assertEquals(RuleOutcome.Saved, repository.save(account, junk, replaceEdits = true))
            assertTrue("grace@agency.example" !in server.uploaded, server.uploaded)
        }

    @Test
    fun aFolderLeftOutOfASaveLosesItsLastRule() =
        runTest {
            val scripts = """[{"id": "S1", "name": "Mine", "blobId": "B1", "isActive": true}]"""
            val stored = encodeBlock(RuleBlock(listOf(BlockFolder("P", "x", listOf(fromJana)))), support)
            val updated = server.setReply("""{"newState": "s2", "updated": {"S1": null}}""")
            val repository = server.repository(scripts = scripts, stored = stored, set = updated)
            val account = repository.accounts().single()
            assertEquals(RuleOutcome.Saved, repository.save(account, account.rules - "P"))
            assertTrue("jana@agency.example" !in server.uploaded, server.uploaded)
        }

    @Test
    fun theRulesPageKeepsRulesEditedElsewhereToo() =
        runTest {
            val updated = server.setReply("""{"newState": "s2", "updated": {"S1": null}}""")
            val scripts = """[{"id": "S1", "name": "Mine", "blobId": "B1", "isActive": true}]"""
            val first = server.repository(scripts = scripts, stored = handWritten, set = updated)
            val file = mailRule(AddressMatch.Exact("jana@agency.example"))
            assertEquals(RuleOutcome.Saved, first.saveRules(first.accounts().single(), listOf(file)))
            val stored = server.uploaded.replace("\"jana@agency.example\" {", "\"grace@agency.example\" {")
            server.uploaded = ""
            server.calls.clear()
            val repository = server.repository(scripts = scripts, stored = stored, set = updated)
            val account = repository.accounts().single()
            assertTrue(account.changedElsewhere)
            assertEquals(RuleOutcome.EditedElsewhere, repository.saveRules(account, account.mailRules))
            assertEquals("", server.uploaded, "Nothing is uploaded")
            assertFalse(server.calls.any { "SieveScript/set" in it })
            assertEquals(RuleOutcome.Saved, repository.saveRules(account, account.mailRules, replaceEdits = true))
            assertTrue("grace@agency.example" !in server.uploaded, server.uploaded)
        }

    @Test
    fun theEditorCheckRefusesTextTheServerWouldExpand() =
        runTest {
            val repository = server.repository()
            val account = repository.accounts().single()
            val hostile = mailRule(AddressMatch.Exact("boss\${1}@corp.example"))
            assertEquals(RuleCheck.UnwritableText, repository.check(account, hostile, emptyList()))
            assertEquals(
                RuleOutcome.Failed(RuleFailure.UnwritableText),
                repository.saveRules(account, listOf(hostile)),
            )
            assertEquals("", server.uploaded, "Nothing is uploaded")
        }

    private fun mailRule(from: AddressMatch) =
        MailRule("r1", 1, "a", Condition.Address(AddressField.From, from), listOf(RuleAction.FileInto("P")))

    @Test
    fun aRuleTheServerWouldExpandIsRefused() =
        runTest {
            val repository = server.repository()
            val boss = AddressMatch.Exact("boss\${1}@corp.example")
            val hostile = FolderRule(RuleCondition.Address(AddressField.From, boss))
            val outcome = repository.save(repository.accounts().single(), mapOf("P" to listOf(fromJana, hostile)))
            assertEquals(RuleOutcome.Failed(RuleFailure.UnwritableText), outcome)
            assertEquals("", server.uploaded, "Nothing is uploaded")
        }

    private val support = RuleSupport(setOf("fileinto", "mailboxid"))

    private companion object {
        const val REQUIRE = """require ["fileinto", "mailboxid"]; # otus-rules"""
    }
}
