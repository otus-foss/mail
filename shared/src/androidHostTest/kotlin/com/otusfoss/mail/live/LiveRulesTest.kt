package com.otusfoss.mail.live

import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.mail.feature.folders.domain.AccountFolderRules
import com.otusfoss.mail.feature.folders.domain.FolderRule
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import com.otusfoss.mail.feature.folders.domain.RuleCondition
import com.otusfoss.mail.feature.folders.domain.RuleFailure
import com.otusfoss.mail.feature.folders.domain.RuleOutcome
import com.otusfoss.mail.feature.folders.domain.TextField
import com.otusfoss.mail.feature.folders.domain.TextOperator
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveRulesTest {
    @Test
    fun aSavedRuleFilesNewMailOnTheServer() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val own = OtherClient(server, server.user)
            val folder = own.newFolder()
            val marker = unique("invoice")
            withRules(mail) { account ->
                assertEquals(RuleOutcome.Saved, mail.services.rules.save(account, subjectRule(folder, marker)))
                val reloaded = loadRules(mail)
                assertEquals(1, reloaded.rulesFor(folder).size)

                val sender = LiveMail.signedIn(server, server.other)
                sender.send(sender.draft(server.address(server.user), "Your $marker"))
                own.arrival("Your $marker", folder)
            }
        }

    @Test
    fun movesTheMailThatIsAlreadyThere() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val own = OtherClient(server, server.user)
            val folder = own.newFolder()
            val marker = unique("receipt")
            own.create(own.mailbox("inbox"), SeedMail("Old $marker"))
            val rule = FolderRule(RuleCondition.Text(TextField.Subject, TextOperator.Contains, marker))
            withRules(mail) {
                // Stalwart indexes subjects a moment after a mail arrives.
                eventually {
                    mail.services.rules
                        .existingCount(mail.loginId, folder, rule)
                        .takeIf { it == 1 }
                }
                assertEquals(1, mail.services.rules.existingCount(mail.loginId, folder, rule))
                assertEquals(1, mail.services.rules.moveExisting(mail.loginId, folder, rule))
                assertEquals(listOf("Old $marker"), own.emailsIn(folder).map { it.text("subject") })
            }
        }

    @Test
    fun refusesToOverwriteAChangeMadeSinceTheRulesWereRead() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val own = OtherClient(server, server.user)
            val first = own.newFolder()
            val second = own.newFolder()
            withRules(mail) { stale ->
                assertEquals(RuleOutcome.Saved, mail.services.rules.save(stale, subjectRule(first, unique("a"))))
                val outcome = mail.services.rules.save(stale, subjectRule(second, unique("b")))
                assertEquals(RuleOutcome.Failed(RuleFailure.ChangedElsewhere), outcome)
            }
        }

    @Test
    fun anOutOfOfficeReplyKeepsRunningNextToRulesOrBlocksThem() =
        live { server ->
            val own = OtherClient(server, server.user)
            val session = own.connection.session()
            assumeTrue("${server.name} has no out-of-office", session.accountFor(VACATION.capability) != null)
            val mail = LiveMail.signedIn(server)
            val folder = own.newFolder()
            val marker = unique("away")
            setVacation(own, enabled = true)
            try {
                val account = runnableRules(mail)
                val outcome = mail.services.rules.save(account, subjectRule(folder, marker))
                if (outcome != RuleOutcome.Saved) {
                    assertEquals(RuleOutcome.Failed(RuleFailure.VacationActive), outcome)
                    return@live
                }
                val sender = LiveMail.signedIn(server, server.other)
                sender.send(sender.draft(server.address(server.user), "Hello $marker"))
                own.arrival("Hello $marker", folder)
                OtherClient(server, server.other).arrival(VACATION_SUBJECT)
            } finally {
                setVacation(own, enabled = false)
                clearRules(mail)
            }
        }

    private suspend fun loadRules(mail: LiveMail): AccountFolderRules =
        mail.services.rules
            .accounts()
            .single { it.accountId == mail.loginId }

    /** Runs [test] on an account that can run rules, and takes its rules away again. */
    private suspend fun withRules(
        mail: LiveMail,
        test: suspend (AccountFolderRules) -> Unit,
    ) {
        val account = runnableRules(mail)
        try {
            test(account)
        } finally {
            clearRules(mail)
        }
    }

    /**
     * The account's rules, skipped where the server cannot file mail by Sieve. Asks the server
     * itself, so a Mail that misreads a server that can fails, not skips.
     */
    private suspend fun runnableRules(mail: LiveMail): AccountFolderRules {
        val sieve = OtherClient(mail.server, mail.username).capability(JmapCapability.SIEVE)
        val extensions = (sieve?.get("sieveExtensions") as? JsonArray).orEmpty().map { it.jsonPrimitive.content }
        assumeTrue("${mail.server.name} cannot run rules", "fileinto" in extensions)
        val account = loadRules(mail)
        assertTrue(account.availability is RuleAvailability.Available, "Rules: ${account.availability}")
        return account
    }

    private suspend fun clearRules(mail: LiveMail) {
        val account = loadRules(mail)
        if (account.script == null) return
        val outcome = mail.services.rules.save(account, emptyMap(), replaceEdits = true)
        assertTrue(outcome is RuleOutcome.Saved, "Rules were not cleared: $outcome")
    }

    private fun subjectRule(
        folderId: String,
        text: String,
    ) = mapOf(folderId to listOf(FolderRule(RuleCondition.Text(TextField.Subject, TextOperator.Contains, text))))

    private suspend fun setVacation(
        client: OtherClient,
        enabled: Boolean,
    ) {
        val patch =
            buildJsonObject {
                put("isEnabled", enabled)
                put("subject", VACATION_SUBJECT)
                put("textBody", "I am away.")
            }
        val account = assertNotNull(client.connection.session().accountFor(VACATION.capability))
        val result = client.connection.call(SetMethod(VACATION, account, update = mapOf("singleton" to patch)))
        assertTrue("singleton" in result.updated, "Out-of-office was not set: ${result.firstError}")
    }

    private companion object {
        val VACATION =
            JmapType("VacationResponse", "urn:ietf:params:jmap:vacationresponse", JsonObject.serializer())
        const val VACATION_SUBJECT = "Away until Monday"
    }
}
