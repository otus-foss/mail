package com.otusfoss.mail.live

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.JmapType
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.mail.feature.folders.domain.FolderOutcome
import com.otusfoss.mail.feature.folders.domain.RuleAvailability
import io.ktor.client.engine.okhttp.OkHttp
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveAccountTest {
    @Test
    fun usesEachCapabilitysOwnAccount() =
        live { server ->
            val split = SplitAccounts()
            val own = OtherClient(server, server.user)
            val folder = own.newFolder()
            own.create(folder, SeedMail("Split"))
            val session = own.connection.session()
            val mail = LiveMail.signedIn(server, engine = OkHttp.create { addInterceptor(split) })

            mail.row(folder, "Split")
            val subject = unique("Across accounts")
            mail.send(mail.draft(server.address(server.other), subject))
            OtherClient(server, server.other).arrival(subject)
            if (session.accountFor(JmapCapability.CONTACTS) != null) {
                val contacts = mail.services.contacts.load()
                assertTrue(contacts.hasContacts && contacts.books.isNotEmpty(), "Contacts did not load")
            }
            assertEquals(emptyList(), split.wrong)
            if (session.accountFor(JmapCapability.SIEVE) != null) {
                val rules =
                    mail.services.rules
                        .accounts()
                        .single { it.accountId == mail.loginId }
                assertTrue(rules.availability is RuleAvailability.Available, "Rules: ${rules.availability}")
            }
            assertEquals(emptyList(), split.wrong)
        }

    @Test
    fun aMailboxSharedForReadingOnlyIsListedApartAndRefusesChanges() =
        live { server ->
            val owner = OtherClient(server, server.other)
            val reader = OtherClient(server, server.user)
            assumeTrue("${server.name} has no standard sharing", MAIL_SHARE in reader.connection.session().capabilities)
            // Cyrus names people by user name in shareWith, Stalwart by account id.
            val person = if (server.name == "cyrus") server.user else reader.account()
            val name = unique("Shared")
            val folder = owner.newFolder(name)
            owner.create(folder, SeedMail("Read me", to = server.address(server.other)))
            share(owner, folder, person, readable = true)
            try {
                val mail = LiveMail.signedIn(server)
                val account =
                    mail.services.folders
                        .accounts()
                        .single { it.accountId == mail.loginId }
                val shared = account.shared.flatMap { it.folders }.firstOrNull { it.name == name }
                assertNotNull(shared, "Not listed as shared: ${account.shared.map { it.owner to it.folders.size }}")
                assertFalse(account.folders.any { it.name == name }, "A shared mailbox is among the user's own")
                assertFalse(shared.rights.mayAddItems || shared.rights.mayRename || shared.rights.mayDelete)

                val outcome = mail.services.folders.rename(shared, "Renamed")
                assertTrue(outcome is FolderOutcome.Failed, "The server let a reader rename it: $outcome")
            } finally {
                share(owner, folder, person, readable = false)
            }
        }

    @Test
    fun mailStillWorksWithoutContactsSieveOrSubmission() =
        live { server ->
            val username = server.limited ?: server.user
            val own = OtherClient(server, username)
            val session = own.connection.session()
            val lacking =
                listOf(JmapCapability.CONTACTS, JmapCapability.SIEVE, JmapCapability.SUBMISSION)
                    .filter { session.accountFor(it) == null }
                    .toSet()
            assumeTrue("$username on ${server.name} has contacts, Sieve and submission", lacking.isNotEmpty())
            println("${server.name}: $username has no ${lacking.map { it.substringAfterLast(':') }}")
            val folder = own.newFolder()
            own.create(folder, SeedMail("Still here"))
            val mail = LiveMail.signedIn(server, username)
            mail.row(folder, "Still here")

            if (JmapCapability.SIEVE in lacking) {
                val rules =
                    mail.services.rules
                        .accounts()
                        .single { it.accountId == mail.loginId }
                assertEquals(RuleAvailability.RulesUnavailable, rules.availability)
            }
            if (JmapCapability.SUBMISSION in lacking) {
                assertEquals(emptyList(), mail.services.drafts.identities(mail.loginId))
                val outcome = mail.services.drafts.save(mail.draft(server.address(server.other), "Kept"))
                assertTrue(outcome.isSuccess, "A draft could not be saved: ${outcome.exceptionOrNull()}")
            }
            if (JmapCapability.CONTACTS in lacking) {
                val contacts = mail.services.contacts.load()
                assertEquals(false to emptyList<String>(), contacts.hasContacts to contacts.failedLogins)
            }
        }

    private suspend fun share(
        owner: OtherClient,
        folderId: String,
        person: String,
        readable: Boolean,
    ) {
        val account = owner.account()
        val patch =
            buildJsonObject {
                putJsonObject("shareWith") {
                    if (readable) putJsonObject(person) { put("mayReadItems", true) }
                }
            }
        // Cyrus wants the mail capability named beside the sharing one.
        val result =
            owner.connection.request {
                call(GetMethod(MAILBOX, account, JmapIds.Of(listOf(folderId)), listOf("id")))
                call(SetMethod(SHARED_MAILBOX, account, update = mapOf(folderId to patch)))
            }
        check(folderId in result.updated) { "Sharing was not set: ${result.firstError}" }
    }

    private companion object {
        const val MAIL_SHARE = "urn:ietf:params:jmap:mail:share"
        val SHARED_MAILBOX = JmapType("Mailbox", MAIL_SHARE, JsonObject.serializer())
    }
}
