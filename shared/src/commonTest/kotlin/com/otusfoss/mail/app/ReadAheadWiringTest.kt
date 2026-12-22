package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.data.AheadServer
import com.otusfoss.mail.core.dates.data.READ_AHEAD_PLACE
import com.otusfoss.mail.core.dates.data.aheadMail
import com.otusfoss.mail.core.dates.data.records
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.messages.domain.BodyPrefetch
import com.otusfoss.mail.core.remoteimages.data.TestNetwork
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

/** Reading ahead as `MailServices` runs it: what the settings and the network allow, and removal. */
class ReadAheadWiringTest {
    private val cache = InMemoryMailCache()
    private val server = AheadServer()
    private val network = TestNetwork()
    private var read = ReadBehavior()
    private val devices = MailDeviceStores(cache = cache)

    private val services =
        MailServices(
            adaLogins(),
            stores = devices,
            host = MailPlatform(network = network, readBehavior = { read }),
            main = Dispatchers.Unconfined,
            domains = testSuffixes(),
            createClient = { JmapClient(server.engine) },
        )

    private fun add(
        id: String,
        ago: Int = 1,
    ) {
        val received = Clock.System.now() - if (ago == 0) 1.minutes else ago.days
        server.add(aheadMail(id).copy(receivedAt = received.toString()))
    }

    private suspend fun passed(): Set<String> {
        services.dates.ahead.pass()
        return cache.records().keys
    }

    /** The first pass, then a mail that arrives: which of the two each setting and network reads. */
    private suspend fun readWith(
        prefetch: BodyPrefetch,
        metered: Boolean = false,
        dataSaver: Boolean = false,
    ): Set<String> {
        val fresh = ReadAheadWiringTest()
        fresh.read = ReadBehavior(prefetch = prefetch)
        fresh.network.metered = metered
        fresh.network.dataSaver = dataSaver
        fresh.add("old")
        fresh.passed()
        fresh.add("new", ago = 0)
        return fresh.passed()
    }

    @Test
    fun downloadMailAheadAndTheNetworkDecideWhatIsRead() =
        runTest {
            val both = setOf("old", "new")
            val none = emptySet<String>()

            assertEquals(both, readWith(BodyPrefetch.Always))
            assertEquals(both, readWith(BodyPrefetch.Unmetered))
            // A login read for the first time on a metered network is followed from then.
            assertEquals(setOf("new"), readWith(BodyPrefetch.Always, metered = true))
            assertEquals(none, readWith(BodyPrefetch.Unmetered, metered = true))
            assertEquals(none, readWith(BodyPrefetch.Never))
            assertEquals(none, readWith(BodyPrefetch.Always, dataSaver = true))
            assertEquals(none, readWith(BodyPrefetch.Unmetered, dataSaver = true))
        }

    @Test
    fun whatItReadsShowsInTheDates() =
        runTest {
            add("m1")

            passed()

            assertEquals(
                1,
                services.dates.kept[
                    com.otusfoss.mail.core.remoteimages.domain
                        .MessageKey("ada", "m1"),
                ].size,
            )
        }

    @Test
    fun theSwitchStartsFromWhereItStopped() =
        runTest {
            add("old")
            passed()
            read = ReadBehavior(findDates = false)
            add("new", ago = 0)
            val before = server.requests.size

            passed()
            assertEquals(before, server.requests.size)
            read = ReadBehavior()

            assertEquals(setOf("old", "new"), passed())
            assertEquals(listOf("old", "new"), server.bodyAsks())
        }

    @Test
    fun anAccountRemovedDuringAPassLeavesNothing() =
        runTest {
            add("m1")
            val reading = CompletableDeferred<Unit>()
            val removed = CompletableDeferred<Unit>()
            server.before = { calls ->
                if (calls.any { "fetchTextBodyValues" in it.arguments }) {
                    reading.complete(Unit)
                    removed.await()
                }
            }
            val pass = async { services.dates.ahead.pass() }
            reading.await()

            services.accounts.remove("ada")
            removed.complete(Unit)
            pass.await()

            assertEquals(emptyMap(), cache.records())
            assertNull(cache.value("ada", READ_AHEAD_PLACE))
        }
}
