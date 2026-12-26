package com.otusfoss.mail.app

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailScopeChoice
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** The Inbox as the app wires it, with a ticket for today in an older mail that was filed away. */
class DatedListWiringTest {
    private val server =
        FakeMailServer(FOLDERS, listOf(emailAt("m1", 9), emailAt("old", 1, "r")).joinToString())

    private val behavior = MailBehaviorState()

    private fun services() =
        MailServices(
            adaLogins(),
            stores = MailDeviceStores(cache = InMemoryMailCache()),
            host = MailPlatform(readBehavior = { behavior.behavior.read }),
            // A JVM test has no main thread.
            main = Dispatchers.Unconfined,
            domains = testSuffixes(),
            createClient = { JmapClient(stalwartLike(api = server::answer)) },
        )

    private fun MailServices.ticketToday(): Pair<String, DateRecord> =
        "old" to record(0, MailDate(DateKind.Event, clock.today, source = DateSource.Booking))

    /** Waits for [state], passing on the state writes that no screen is there to apply. */
    private suspend fun await(state: () -> Boolean) =
        withContext(Dispatchers.Default) {
            withTimeout(10.seconds) {
                while (!state()) {
                    Snapshot.sendApplyNotifications()
                    delay(10)
                }
            }
        }

    @Test
    fun aDateTheUserRemovesAndTheSwitchMoveItsRowAtOnce() =
        runTest {
            val services = services()
            services.dates.kept.add("ada", mapOf(services.ticketToday()))
            val states =
                MailStates(services, SharedSettings(), backgroundScope, behavior, { MailScopeChoice.All }, {}) {
                    error("no dates")
                }
            val feed = states.list.feed
            val ids = { feed.messages.map { it.emailId } }

            feed.refresh()
            await { ids() == listOf("old", "m1") }

            val undo = services.dates.kept.remove(MessageKey("ada", "old"))
            await { ids() == listOf("m1") }
            undo()
            await { ids() == listOf("old", "m1") }

            behavior.update { it.copy(read = it.read.copy(findDates = false)) }
            await { ids() == listOf("m1") }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun aListShownMomentsAgoDoesNotComeBackWithARemovedTicket() =
        runTest {
            val services = services()
            services.dates.kept.add("ada", mapOf(services.ticketToday()))
            val states =
                MailStates(services, SharedSettings(), backgroundScope, behavior, { MailScopeChoice.All }, {}) {
                    error("no dates")
                }
            val feed = states.list.feed
            val ids = { feed.messages.map { it.emailId } }
            feed.refresh()
            await { ids() == listOf("old", "m1") }
            feed.show(MailScope.Folder("ada", "r"))
            await { ids() == listOf("old") && !feed.loading }

            services.dates.kept.remove(MessageKey("ada", "old"))
            Snapshot.sendApplyNotifications()
            runCurrent()
            feed.show(null)

            assertEquals(emptyList(), ids(), "The list as it was is not shown again")
            await { ids() == listOf("m1") }
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun theUpcomingPageTakesInFoundDatesOnceTheyHoldStill() =
        runTest {
            val services = services()
            val states =
                MailStates(services, SharedSettings(), backgroundScope, behavior, { MailScopeChoice.All }, {}) {
                    error("no dates")
                }
            val feed = states.list.feedOf(MailScope.Upcoming, backgroundScope)
            val ids = { feed.messages.map { it.emailId } }
            feed.refresh()
            await { !feed.loading }
            assertEquals(emptyList(), ids())

            services.dates.kept.add("ada", mapOf(services.ticketToday()))
            Snapshot.sendApplyNotifications()
            runCurrent()
            assertEquals(emptyList(), ids(), "Not a load for every mail read")

            advanceTimeBy(2.seconds)
            await { ids() == listOf("old") }
            val undo = services.dates.kept.remove(MessageKey("ada", "old"))
            await { ids().isEmpty() }
            undo()
            await { ids() == listOf("old") }
            behavior.update { it.copy(read = it.read.copy(findDates = false)) }
            await { ids().isEmpty() }
        }

    private companion object {
        const val FOLDERS = """{"id": "a", "name": "Inbox", "role": "inbox"}, {"id": "r", "name": "Receipts"}"""
    }
}
