package com.otusfoss.mail.live

import com.otusfoss.core.accounts.domain.ConnectFailure
import com.otusfoss.core.accounts.domain.ConnectOutcome
import com.otusfoss.core.accounts.domain.JmapAccountDraft
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.mail.app.MailServices
import org.junit.Assume.assumeTrue
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class LiveSessionTest {
    @Test
    fun signsInThroughDiscovery() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val account =
                mail.services.accounts
                    .accounts()
                    .single()
            assertEquals(mail.loginId, account.id)
            assertFalse(account.addressesMissing, "Sending addresses could not be read")
        }

    @Test
    fun refusesAWrongPassword() =
        live { server ->
            assumeTrue("The Cyrus test server accepts any password", server.name != "cyrus")
            val services = MailServices(createClient = { liveClient() })
            val draft = JmapAccountDraft(server.url, server.user, "not-${server.password}")
            val outcome = services.accounts.connect(draft)
            assertEquals(ConnectOutcome.Failed(ConnectFailure.WrongCredentials), outcome)
            assertTrue(services.accounts.accounts().isEmpty())
        }

    @Test
    fun readsTheServersCapabilitiesAndLimits() =
        live { server ->
            val session = OtherClient(server, server.user).connection.session()
            val account = assertNotNull(session.accountFor(JmapCapability.MAIL))
            println("capabilities ${session.capabilities.sorted()}")
            println("account ${session.accounts[account]?.capabilities?.sorted()}")
            println("limits ${session.capabilityObjects[JmapCapability.CORE]}")
            assertNotNull(session.maxObjectsInGet)
            assertNotNull(session.maxSizeUpload)
            if (server.limits) assertEquals(40L, session.maxObjectsInGet)
        }

    @Test
    fun listsTheAddressesItMaySendFrom() =
        live { server ->
            val mail = LiveMail.signedIn(server)
            val identities = mail.services.drafts.identities(mail.loginId)
            assertTrue(
                identities.any { it.sender.address.equals(mail.address, ignoreCase = true) },
                "Identities: ${identities.map { it.sender.address }}",
            )
        }
}
