package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.data.AheadServer
import com.otusfoss.mail.core.dates.data.aheadMail
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.remoteimages.data.TestNetwork
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.adaLogins
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds

/** A date whose record is saved shows, also when what was reading it is cancelled right after the write. */
class DatesCutOffWiringTest {
    private val cache = CutAfterDates(InMemoryMailCache())
    private val server = AheadServer()
    private val services =
        MailServices(
            adaLogins(),
            stores = MailDeviceStores(cache = cache),
            host = MailPlatform(network = TestNetwork()),
            main = Dispatchers.Unconfined,
            domains = testSuffixes(),
            createClient = { JmapClient(server.engine) },
        )
    private val mail = aheadMail("m1").copy(receivedAt = (Clock.System.now() - 1.days).toString())

    @Test
    fun aPassCutOffAfterTheWriteStillShowsTheDate() =
        runTest {
            server.add(mail)

            cutOff { services.dates.ahead.pass() }

            assertShows()
        }

    @Test
    fun readingTheBodiesOnTheDeviceCutOffAfterTheWriteStillShowsTheDate() =
        runTest {
            cache.write("ada") { putObject(CacheKind.Body, mail.id, EmailObject.serializer(), mail) }

            cutOff { services.dates.readMissing() }

            assertShows()
        }

    private suspend fun cutOff(work: suspend () -> Unit) =
        coroutineScope {
            val job = launch(start = CoroutineStart.LAZY) { work() }
            cache.cut = job
            job.join()
            assertTrue(job.isCancelled, "The write of the record came before the end of the work")
        }

    private suspend fun assertShows() =
        withContext(Dispatchers.Default) {
            withTimeout(5.seconds) {
                while (services.dates.kept[MessageKey("ada", mail.id)].isEmpty()) delay(10)
            }
        }
}

/** [storage], cancelling [cut] as soon as a date record is saved. */
private class CutAfterDates(
    private val storage: MailCache,
) : MailCache by storage {
    var cut: Job? = null

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        storage.write(loginId, changes)
        if (storage.ids(loginId, CacheKind.Dates).isNotEmpty()) cut?.cancel()
    }
}
