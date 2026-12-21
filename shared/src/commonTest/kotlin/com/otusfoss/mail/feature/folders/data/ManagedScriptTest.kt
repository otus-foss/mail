package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.feature.folders.domain.RuleSupport
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Stalwart 1.2's `managed` script, which holds its vacation reply and `x:MailRule`s. */
class ManagedScriptTest {
    private val support = RuleSupport(setOf("fileinto", "include"))
    private val managed = SieveScriptObject("S0", MANAGED_SCRIPT, "B0", isActive = true)
    private val sieve = ArrivalSieve(listOf("if true {", "    stop;", "}"), listOf("fileinto"), emptyList())

    @Test
    fun anActiveManagedScriptMovesTheBlockIntoOtusMailWhichRunsItFirst() =
        runTest {
            val plan = assertNotNull(planScript(listOf(managed), support) { error("managed is never read") })
            assertNull(plan.target, "Otus Mail is created")
            assertTrue(plan.includesManaged)
            val written = plan.withManaged(sieve)
            assertEquals(MANAGED_INCLUDE, written.lines.first())
            assertEquals(listOf("fileinto", "include"), written.extensions)
        }

    @Test
    fun anExistingOtusMailScriptTakesTheBlockAndIsActivated() =
        runTest {
            val otus = SieveScriptObject("S1", RULES_SCRIPT, "B1")
            val plan = assertNotNull(planScript(listOf(managed, otus), support) { "keep;\n" })
            assertEquals(otus, plan.target)
            assertTrue(plan.includesManaged)
        }

    @Test
    fun aBlockThatIncludedManagedKeepsDoingSoOnceItRuns() =
        runTest {
            val otus = SieveScriptObject("S1", RULES_SCRIPT, "B1", isActive = true)
            val inactive = managed.copy(isActive = false)
            val stored = StoredRules(emptyList())
            val text = encodeRulesBlock(stored, listOf(MANAGED_INCLUDE))
            val plan = assertNotNull(planScript(listOf(inactive, otus), support) { text })
            assertEquals(otus, plan.target)
            assertTrue(plan.includesManaged, "Stalwart counts an included managed script as running")
            assertFalse(plan.changedElsewhere)

            val without =
                assertNotNull(planScript(listOf(inactive, otus), support) { encodeRulesBlock(stored, emptyList()) })
            assertFalse(without.includesManaged, "An inactive managed script stays off")
            assertEquals(sieve, without.withManaged(sieve))
        }

    @Test
    fun anOldRulesScriptThatManagedPushedAsideIsStillConverted() =
        runTest {
            val old = SieveScriptObject("S1", RULES_SCRIPT, "B1")
            val v1 = "# otus-rules-v1 {\"rules\":[]}\r\nrequire [\"fileinto\"];\r\n"
            val plan = assertNotNull(planScript(listOf(managed, old), support) { v1 })
            assertEquals(old, plan.target)
            assertTrue(plan.migrated, "Its old Sieve is replaced, not kept beside the block")
            assertEquals("", plan.text)
            assertTrue(plan.includesManaged)
        }

    @Test
    fun anOldRulesScriptThatRanManagedKeepsRunningIt() =
        runTest {
            val old = SieveScriptObject("S1", RULES_SCRIPT, "B1", isActive = true)
            val v1 = "# otus-rules-v1 {\"rules\":[],\"keep\":\"managed\"}\r\nrequire [\"fileinto\"];\r\n"
            val plan = assertNotNull(planScript(listOf(managed.copy(isActive = false), old), support) { v1 })
            assertTrue(plan.migrated)
            assertTrue(plan.includesManaged)
            val noInclude = RuleSupport(setOf("fileinto"))
            assertFalse(assertNotNull(planScript(listOf(old), noInclude) { v1 }).includesManaged)
        }

    @Test
    fun theCapabilityGivesTheForwardLimit() {
        val json = Json { ignoreUnknownKeys = true }
        val capability = json.decodeFromString(SieveCapability.serializer(), """{"maxNumberRedirects": 1}""")
        assertEquals(1L, capability.maxNumberRedirects)
        assertNull(
            json.decodeFromString(SieveCapability.serializer(), """{"maxNumberRedirects": null}""").maxNumberRedirects,
        )
    }

    @Test
    fun withoutIncludeAnActiveManagedScriptStillBlocksRules() =
        runTest {
            assertNull(planScript(listOf(managed), RuleSupport(setOf("fileinto"))) { "" })
            val upperCase = managed.copy(name = "Managed")
            assertNull(planScript(listOf(upperCase), RuleSupport(setOf("fileinto"))) { "" })
        }
}
