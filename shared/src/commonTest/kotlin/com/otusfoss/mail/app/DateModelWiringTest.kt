package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.datemodel.TINY_MODEL
import com.otusfoss.mail.core.datemodel.modelFile
import com.otusfoss.mail.core.datemodel.presentation.DateModelStatus
import com.otusfoss.mail.core.dates.data.BrokenCache
import com.otusfoss.mail.core.dates.data.records
import com.otusfoss.mail.core.dates.data.saveBodies
import com.otusfoss.mail.core.dates.data.shopMail
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import io.ktor.client.engine.mock.respond
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds

/** The date model as `MailServices` runs it: with the switch, in quiet moments, and gone with it. */
class DateModelWiringTest {
    private val cache = InMemoryMailCache()
    private val model = modelFile { respond(TINY_MODEL) }
    private var read = ReadBehavior(dateModel = true)
    private val message = MessageKey("ada", "m1")

    private val day =
        Clock.System
            .now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date
            .plus(9, DateTimeUnit.DAY)

    /** Words the tiny model takes for an event, and the finder for nothing. */
    private val left =
        shopMail(text = "we meet on $day.", subject = "").copy(receivedAt = Clock.System.now().toString())

    private fun services(stored: MailCache = cache) =
        MailServices(
            adaLogins(),
            stores = MailDeviceStores(cache = stored, dateModel = model),
            host = MailPlatform(readBehavior = { read }),
            main = Dispatchers.Unconfined,
            domains = testSuffixes(),
            createClient = {
                JmapClient(stalwartLike(DOWNLOAD_SESSION, emptyMap(), { error("unexpected API call: $it") }))
            },
        )

    private fun MailServices.kinds() = dates.kept[message].map { it.kind }

    /** Turns the switch and waits until the model has come or gone. */
    private suspend fun MailServices.turn(on: Boolean) {
        read = read.copy(dateModel = on)
        dates.model.follow(on, asked = true)
        val wanted = if (on) DateModelStatus.Ready else DateModelStatus.Off
        withContext(Dispatchers.Default) {
            withTimeout(5.seconds) { while (dates.model.status != wanted) delay(5) }
        }
        dates.load()
    }

    @Test
    fun aMailTheFinderLeavesOpenIsJudgedInAQuietMomentAndNotWhenItIsOpened() =
        runTest {
            cache.saveBodies(left)
            val services = services()
            services.turn(on = true)

            services.dates.bodiesSaved(services.cache, "ada", listOf(left))
            assertEquals(emptyList(), services.kinds())
            services.dates.judgeLeftOpen()

            assertEquals(listOf(DateKind.Event), services.kinds())
        }

    @Test
    fun whileAMailMayBeOnScreenNothingIsJudgedUntilTheNextList() =
        runTest {
            cache.saveBodies(left)
            val services = services()
            services.turn(on = true)
            services.dates.foreground.list {}
            services.dates.foreground
                .opened(emptyFlow<Unit>())
                .collect()

            services.dates.judgeLeftOpen()
            assertEquals(emptyList(), services.kinds())

            services.dates.foreground.list {}
            services.dates.judgeLeftOpen()
            assertEquals(listOf(DateKind.Event), services.kinds())
        }

    @Test
    fun mailTheCacheCouldNotReadIsJudgedInTheNextQuietMoment() =
        runTest {
            cache.saveBodies(left)
            val locked = BrokenCache(cache)
            val services = services(locked)
            services.turn(on = true)
            services.dates.readMissing()

            locked.readsFail = true
            services.dates.judgeLeftOpen()
            assertEquals(emptyList(), services.kinds())

            locked.readsFail = false
            services.dates.judgeLeftOpen()
            assertEquals(listOf(DateKind.Event), services.kinds())
        }

    @Test
    fun turningItOffAlsoHidesWhatTheCacheHasLost() =
        runTest {
            cache.saveBodies(left)
            val services = services()
            services.turn(on = true)
            services.dates.judgeLeftOpen()
            cache.forget("ada")

            services.turn(on = false)

            assertEquals(emptyList(), services.kinds())
        }

    @Test
    fun turningItOffHidesWhatItFoundAndTurningItOnShowsItAgain() =
        runTest {
            cache.saveBodies(left)
            val services = services()
            services.turn(on = true)
            services.dates.judgeLeftOpen()

            services.turn(on = false)
            assertEquals(emptyList(), services.kinds())
            assertEquals(1, cache.records().getValue("m1").judge, "the record keeps it")
            services.turn(on = true)

            assertEquals(listOf(DateKind.Event), services.kinds())
        }

    @Test
    fun theNextStartShowsWhatTheModelFoundOnlyWhileTheSwitchIsOn() =
        runTest {
            cache.saveBodies(left)
            services().run {
                turn(on = true)
                dates.judgeLeftOpen()
            }

            val on = services().also { it.dates.load() }
            read = ReadBehavior(dateModel = false)
            val off = services().also { it.dates.load() }

            assertEquals(listOf(DateKind.Event), on.kinds())
            assertEquals(emptyList(), off.kinds())
        }

    @Test
    fun aMailOpenedWhileFindDatesWasOffIsJudgedOnceItIsOnAgain() =
        runTest {
            val services = services()
            services.turn(on = true)
            services.dates.judgeLeftOpen()
            read = read.copy(findDates = false)
            cache.saveBodies(left)
            services.dates.bodiesSaved(services.cache, "ada", listOf(left))

            read = read.copy(findDates = true)
            services.dates.readMissing()
            services.dates.judgeLeftOpen()

            assertEquals(listOf(DateKind.Event), services.kinds())
        }

    @Test
    fun withoutTheModelOrWithFindDatesOffNothingIsJudged() =
        runTest {
            cache.saveBodies(left)
            val services = services()
            services.dates.readMissing()
            services.dates.judgeLeftOpen()
            assertEquals(emptyList(), services.kinds())

            services.turn(on = true)
            read = read.copy(findDates = false)
            services.dates.judgeLeftOpen()

            assertEquals(0, cache.records().getValue("m1").judge)
        }
}
