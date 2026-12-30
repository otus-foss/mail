package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginSecret
import com.otusfoss.core.jmap.login.LoginStore
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.data.records
import com.otusfoss.mail.core.dates.data.saveBodies
import com.otusfoss.mail.core.dates.data.shopMail
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.ReadBehavior
import com.otusfoss.mail.feature.read.data.OPENED_MESSAGE
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.DOWNLOAD_SESSION
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds

/** The dates in mail as `MailServices` keeps them: read from saved bodies, and gone with their account. */
class DateWiringTest {
    private val cache = InMemoryMailCache()
    private var read = ReadBehavior()
    private val invoice = MessageKey("ada", "m1")

    private val bill = shopMail()

    private fun services(
        logins: LoginStore = adaLogins(),
        api: String? = null,
        stored: MailCache = cache,
    ) = MailServices(
        logins,
        stores = MailDeviceStores(cache = stored),
        host = MailPlatform(readBehavior = { read }),
        // A JVM test has no main thread.
        main = Dispatchers.Unconfined,
        domains = testSuffixes(),
        createClient = {
            JmapClient(stalwartLike(DOWNLOAD_SESSION, emptyMap(), { api ?: error("unexpected API call: $it") }))
        },
    )

    private fun MailServices.count() = dates.kept[invoice].size

    @Test
    fun bodiesOnTheDeviceAreReadAndTheirRecordsShowAtTheNextStart() =
        runTest {
            cache.saveBodies(bill)

            val first = services()
            first.dates.load()
            assertEquals(0, first.count(), "Nothing was read before")
            first.dates.readMissing()
            val next = services()
            next.dates.load()

            assertEquals(1, first.count())
            assertEquals(1, next.count())
        }

    @Test
    fun whileTheSwitchIsOffNothingIsReadOrSaved() =
        runTest {
            cache.saveBodies(bill)
            read = ReadBehavior(findDates = false)
            val services = services()

            services.dates.load()
            services.dates.bodiesSaved(services.cache, "ada", listOf(bill))
            services.dates.readMissing()

            assertEquals(emptyMap(), cache.records())
            assertEquals(0, services.count())
            read = ReadBehavior()
            services.dates.readMissing()
            assertEquals(1, services.count())
            read = ReadBehavior(findDates = false)
            assertEquals(0, services.count())
            assertEquals(1, cache.records().size, "The records stay")
        }

    @Test
    fun mailTheServerNoLongerHasTakesItsRecordAndBodyAlong() =
        runTest {
            cache.saveBodies(bill)
            val services = services()
            services.dates.readMissing()

            services.dates.lists.gone(setOf(invoice))
            services.dates.readMissing()

            assertEquals(0, services.count())
            assertEquals(emptyMap(), cache.records())
            assertEquals(emptyMap(), services.cache.withAccount("ada") { it.read("ada", CacheKind.Body, listOf("m1")) })
        }

    @Test
    fun aRemovedAccountLeavesNothing() =
        runTest {
            cache.saveBodies(bill)
            val services = services()
            services.dates.readMissing()
            // What a body save under way still holds.
            val held = services.cache.withAccount("ada") { it }

            services.accounts.remove("ada")
            services.dates.bodiesSaved(held, "ada", listOf(bill))
            services.dates.readMissing()

            assertEquals(0, services.count())
            assertEquals(emptyMap(), cache.records())
        }

    @Test
    fun aRemovalThatFailsLeavesTheUsersCorrections() =
        runTest {
            cache.saveBodies(bill)
            val stuck =
                object : MailCache by cache {
                    override suspend fun forget(loginId: String) = error("Storage unavailable")
                }
            val services = services(stored = stuck)
            services.dates.readMissing()
            services.dates.kept.remove(invoice)

            assertFailsWith<IllegalStateException> { services.accounts.remove("ada") }

            assertEquals(setOf(invoice), services.dates.kept.decisions.keys)
        }

    @Test
    fun loginsThatCannotBeReadAreLoadedByALaterCall() =
        runTest {
            cache.saveBodies(bill)
            services().dates.readMissing()
            val logins = LockedLogins()
            val services = services(logins)

            services.dates.load()
            assertEquals(0, services.count())
            logins.locked = false
            services.dates.load()

            assertEquals(1, services.count())
        }

    @Test
    fun recordsTheCacheCouldNotReadAreShownByALaterCall() =
        runTest {
            cache.saveBodies(bill)
            services().dates.readMissing()
            val locked = LockedCache(cache, locked = "ada")
            val services = services(adaLogins(ADA_LOGIN.copy(id = "bob")), stored = locked)

            services.dates.load()
            assertEquals(0, services.count())
            locked.locked = null
            services.dates.load()
            services.dates.load()

            assertEquals(1, services.count())
            assertEquals(listOf("ada", "bob", "ada"), locked.read, "Bob's were read once")
        }

    @Test
    fun anOpenedMailGetsItsDates() =
        runTest {
            val email = """{"id":"e1","receivedAt":"2027-01-04T09:30:00Z","attachments":[],
                "from":[{"email":"billing@tickets.example.ch"}],
                "header:Authentication-Results:asRaw:all":["mail.example.org; dmarc=pass header.from=tickets.example.ch"],
                "textBody":[{"partId":"1","type":"text/plain"}],
                "bodyValues":{"1":{"value":"Payable by 29 January 2027"}}}"""
            val services = services(api = """{"methodResponses":[["Email/get",{"state":"e","list":[$email]},"c0"]]}""")

            services.bodies.content(OPENED_MESSAGE).toList()

            // The body is saved, and so read, after it shows.
            withContext(Dispatchers.Default) {
                withTimeout(5.seconds) { while (services.dates.kept[MessageKey("ada", "e1")].isEmpty()) delay(10) }
            }
        }

    /** A cache that cannot read [locked]'s objects for now, and notes whose it was asked for. */
    private class LockedCache(
        private val stored: MailCache,
        var locked: String?,
    ) : MailCache by stored {
        val read = mutableListOf<String>()

        override suspend fun readAll(
            loginId: String,
            kind: CacheKind,
        ): Map<String, String> {
            read += loginId
            if (loginId == locked) throw CacheStorageException(IllegalStateException("Locked"), transient = true)
            return stored.readAll(loginId, kind)
        }
    }

    /** Ada's login in a store that cannot be read while [locked], as before the first unlock. */
    private class LockedLogins(
        private val saved: LoginStore = adaLogins(),
        var locked: Boolean = true,
    ) : LoginStore by saved {
        override fun logins(): List<JmapLogin> = if (locked) throw LoginStoreException("locked") else listOf(ADA_LOGIN)

        override fun secret(id: String): LoginSecret = saved.secret(id)
    }
}
