package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.feature.notifications.data.Alerts
import com.otusfoss.mail.feature.notifications.domain.NewMail
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.STALWART_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.at
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.reminder
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** A reminder reads what ends its mail's code from the device: the saved record and the setting. */
class ReminderCodeAlertsTest {
    private val server =
        FakeMailServer("""{"id": "a", "name": "Inbox", "role": "inbox"}""", emailAt("m1", 10))
    private val stored = InMemoryMailCache()
    private val alerts = Alerts()

    @Test
    fun theLifetimeInTheMailsSavedRecordEndsItsCode() =
        runTest {
            val arrived = arrived(5.minutes)
            record(arrived, lifetime = 10.minutes)

            val end = assertOneAlert(remind()).codeExpiresAt

            // Valid through the minute ten after its arrival.
            assertEquals(arrived.epochSeconds / 60 * 60 + 11 * 60, end?.epochSeconds)
        }

    @Test
    fun withoutARecordACodeIsOverADayAfterItsMailArrived() =
        runTest {
            val arrived = arrived(9.days)

            assertEquals(arrived + 1.days, assertOneAlert(remind()).codeExpiresAt)
        }

    @Test
    fun whileFindDatesInMailIsOffTheRecordEndsNothing() =
        runTest {
            record(arrived(9.days), lifetime = 10.minutes)

            val alert = assertOneAlert(remind(findDates = false))

            assertEquals("482913", alert.code)
            assertNull(alert.codeExpiresAt)
        }

    @Test
    fun aLockedCacheStillPostsTheAlert() =
        runTest {
            record(arrived(5.minutes), lifetime = 1.minutes)

            val alert = assertOneAlert(remind(cache = Locked(stored)))

            assertEquals("482913", alert.code)
            assertNull(alert.codeExpiresAt)
        }

    @Test
    fun anAccountRemovedWhileTheCacheIsReadGetsNoAlert() =
        runTest {
            arrived(5.minutes)
            var removeAccount: suspend () -> Unit = {}
            val cache =
                object : MailCache by stored {
                    override suspend fun read(
                        loginId: String,
                        kind: CacheKind,
                        ids: Collection<String>,
                    ) = stored.read(loginId, kind, ids).also { if (kind == CacheKind.Dates) removeAccount() }
                }
            val services = services(cache = cache)
            removeAccount = { services.reminders.kept.removed(ADA_LOGIN.id) }
            services.reminders.kept.set(reminder("m1", Clock.System.now() - 1.minutes))

            services.reminders.check()

            assertEquals(emptyList(), alerts.shown)
        }

    /** Makes m1 a mail with a code that arrived [ago]; the time it did. */
    private fun arrived(ago: Duration): Instant {
        val arrived = Instant.fromEpochSeconds((Clock.System.now() - ago).epochSeconds)
        server.update("m1") {
            it
                .at("preview", JsonPrimitive("Your code is 482913."))
                .at("receivedAt", JsonPrimitive(arrived.toString()))
        }
        return arrived
    }

    private suspend fun record(
        arrived: Instant,
        lifetime: Duration,
    ) {
        val found = FoundDates(codeLifetime = lifetime)
        val record = DateRecord(DATE_FINDER_VERSION, arrived.toEpochMilliseconds(), found = found)
        stored.write(ADA_LOGIN.id) { putObject(CacheKind.Dates, "m1", DateRecord.serializer(), record) }
    }

    /** The alerts of m1's reminder once it comes due. */
    private suspend fun TestScope.remind(
        findDates: Boolean = true,
        cache: MailCache = stored,
    ): List<NewMail> {
        val services = services(findDates, cache)
        services.reminders.kept.set(reminder("m1", Clock.System.now() - 1.minutes))
        services.reminders.check()
        return alerts.shown
    }

    private fun TestScope.services(
        findDates: Boolean = true,
        cache: MailCache = stored,
    ): MailServices {
        val scheduler = StandardTestDispatcher(testScheduler)
        return MailServices(
            logins = adaLogins(),
            stores = MailDeviceStores(cache = cache),
            host = MailPlatform(alerts = alerts, readBehavior = { ReadBehavior(findDates = findDates) }),
            io = scheduler,
            createClient = { JmapClient(stalwartLike(STALWART_SESSION, emptyMap(), server::answer, scheduler)) },
        )
    }

    private fun assertOneAlert(shown: List<NewMail>): NewMail {
        assertEquals(listOf("m1"), shown.map { it.emailId })
        return shown.single()
    }

    /** A cache that cannot read the saved records for now, as before the first unlock. */
    private class Locked(
        private val stored: MailCache,
    ) : MailCache by stored {
        override suspend fun read(
            loginId: String,
            kind: CacheKind,
            ids: Collection<String>,
        ): Map<String, String> {
            if (kind == CacheKind.Dates) throw CacheStorageException(IllegalStateException("Locked"), transient = true)
            return stored.read(loginId, kind, ids)
        }
    }
}
