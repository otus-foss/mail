package com.otusfoss.mail.app

import com.otusfoss.core.dateformat.DateFormatPreference
import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.dates.data.AheadServer
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.messages.domain.MailAttachment
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.messages.domain.PeopleField
import com.otusfoss.mail.core.remoteimages.data.TestNetwork
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.mailMessage
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the user asks the server for counts as waited for, so reading ahead stays out of its way. */
class ForegroundWiringTest {
    private val server = AheadServer()
    private val services =
        MailServices(
            adaLogins(),
            host = MailPlatform(network = TestNetwork()),
            // Never runs, so loading the accounts asks the server nothing while a request is counted.
            main = StandardTestDispatcher(),
            domains = testSuffixes(),
            createClient = { JmapClient(server.engine) },
        )

    private val message = mailMessage("m1", emailId = "m1")

    private fun TestScope.states() =
        MailStates(
            services,
            SharedSettings(),
            backgroundScope,
            MailBehaviorState(),
            { MailScopeChoice.All },
            {},
            { DateFormatter(DateFormatPreference.DayMonthYearDots) },
        )

    /** Checks that [request], which the server never answers, counts for as long as it waits. */
    private suspend fun TestScope.assertCounts(request: suspend () -> Unit) {
        val asked = CompletableDeferred<Unit>()
        server.reaching = {
            asked.complete(Unit)
            awaitCancellation()
        }
        assertEquals(0, services.dates.foreground.activity.value.running)
        val waiting = launch { request() }
        asked.await()

        assertEquals(1, services.dates.foreground.activity.value.running)
        waiting.cancelAndJoin()
        assertEquals(0, services.dates.foreground.activity.value.running)
    }

    @Test
    fun countingWhatAFilterKeeps() =
        runTest {
            val states = states()

            assertCounts { states.list.filterLookups.count(MailScope.Inbox, MailQuery()) }
        }

    @Test
    fun findingPeopleForAFilter() =
        runTest {
            val states = states()

            assertCounts { states.list.filterLookups.findPeople(PeopleField.From, "grace") }
        }

    @Test
    fun theMailANotificationRepliesTo() =
        runTest {
            val states = states()

            assertCounts { states.messageContent(message) }
        }

    @Test
    fun downloadingAnAttachment() =
        runTest {
            val file = MailAttachment("bill.pdf", "application/pdf", size = 3, blobId = "b1")

            assertCounts { services.attachments.fetch(message, file) }
        }
}
