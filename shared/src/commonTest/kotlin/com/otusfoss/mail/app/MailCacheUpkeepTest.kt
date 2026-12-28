package com.otusfoss.mail.app

import com.otusfoss.core.jmap.login.InMemoryLoginStore
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.storedName
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.files.InMemoryDownloadFolder
import com.otusfoss.mail.core.files.StoredKey
import com.otusfoss.mail.core.files.write
import com.otusfoss.mail.core.settings.domain.KeepMail
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class MailCacheUpkeepTest {
    @Test
    fun removingAnAccountForgetsOnlyItsCachedMail() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            logins.save(JmapLogin("bob", "https://mail.example.com/jmap/session", "bob@example.com", "Bob"), "secret")
            val cache = InMemoryMailCache()
            listOf("ada", "bob").forEach { login -> cache.write(login) { put(CacheKind.Email, "e1", login) } }

            MailServices(logins, stores = MailDeviceStores(cache = cache)).accounts.remove("ada")

            assertEquals(emptyMap(), cache.readAll("ada", CacheKind.Email))
            assertEquals(mapOf("e1" to "bob"), cache.readAll("bob", CacheKind.Email))
        }

    @Test
    fun aRemovalAnEarlierProcessLeftIsFinished() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            val cache = InMemoryMailCache()
            cache.write("ada") { put(CacheKind.Email, "e1", "ada") }
            val removals = InMemoryStringMapStore().apply { write(mapOf("ada" to "")) }

            MailServices(
                logins,
                stores = MailDeviceStores(cache = cache, removals = removals),
            ).accounts.finishRemovals()

            assertEquals(emptyList(), logins.logins())
            assertEquals(emptyMap(), cache.readAll("ada", CacheKind.Email))
            assertEquals(emptyMap(), removals.read())
        }

    @Test
    fun trimmingKeepsBodiesPagesAndCategoriesOfTheLastNinetyDays() =
        runTest {
            val now = Instant.parse("2026-10-18T12:00:00Z")
            val cache = InMemoryMailCache()
            cache.write("ada") {
                put(CacheKind.Body, "old", "old", (now - 91.days).toEpochMilliseconds())
                put(CacheKind.Body, "recent", "recent", (now - 89.days).toEpochMilliseconds())
                put(CacheKind.Email, "old", "old", (now - 91.days).toEpochMilliseconds())
                put(CacheKind.Page, "old", "old", (now - 91.days).toEpochMilliseconds())
                put(CacheKind.Page, "recent", "recent", (now - 89.days).toEpochMilliseconds())
                put(CacheKind.Category, "old", "old", (now - 91.days).toEpochMilliseconds())
                put(CacheKind.Category, "recent", "recent", (now - 89.days).toEpochMilliseconds())
                put(CacheKind.Dates, "old", "old", (now - 91.days).toEpochMilliseconds())
                put(CacheKind.Dates, "ahead", "ahead", (now + 30.days).toEpochMilliseconds())
            }

            MailServices(stores = MailDeviceStores(cache = cache)).trimCache(now)

            assertEquals(setOf("recent"), cache.readAll("ada", CacheKind.Body).keys)
            assertEquals(setOf("recent"), cache.readAll("ada", CacheKind.Page).keys)
            assertEquals(setOf("recent"), cache.readAll("ada", CacheKind.Category).keys)
            assertEquals(setOf("old"), cache.readAll("ada", CacheKind.Email).keys)
            assertEquals(setOf("ahead"), cache.readAll("ada", CacheKind.Dates).keys)
        }

    @Test
    fun eachAccountKeepsItsMailAsLongAsChosen() =
        runTest {
            val now = Instant.parse("2026-10-18T12:00:00Z")
            val cache = InMemoryMailCache()
            val logins = listOf("month", "default", "year", "all")
            logins.forEach { login ->
                cache.write(login) {
                    for (age in listOf(30, 90, 365)) {
                        put(CacheKind.Body, "at $age", "on the edge", (now - age.days).toEpochMilliseconds())
                        val past = now - age.days - 1.milliseconds
                        put(CacheKind.Body, "past $age", "past it", past.toEpochMilliseconds())
                    }
                }
            }
            val choices =
                mapOf("month" to KeepMail.Month, "year" to KeepMail.Year, "all" to KeepMail.Everything)

            services(cache, MailBehavior(keepMail = choices)).trimCache(now)

            suspend fun kept(login: String) = cache.readAll(login, CacheKind.Body).keys
            assertEquals(setOf("at 30"), kept("month"))
            assertEquals(setOf("at 30", "past 30", "at 90"), kept("default"))
            assertEquals(setOf("at 30", "past 30", "at 90", "past 90", "at 365"), kept("year"))
            assertEquals(6, kept("all").size)
        }

    @Test
    fun aMailWithAWrongDateStaysUnlessItsDateSaysItIsOld() =
        runTest {
            val now = Instant.parse("2026-10-18T12:00:00Z")
            val cache = InMemoryMailCache()
            cache.write("ada") {
                put(CacheKind.Body, "undated", "no received time")
                put(CacheKind.Body, "future", "a clock ahead", (now + 4_000.days).toEpochMilliseconds())
                put(CacheKind.Body, "epoch", "a clock at zero", 0)
            }

            services(cache).trimCache(now)

            assertEquals(setOf("undated", "future"), cache.readAll("ada", CacheKind.Body).keys)
        }

    @Test
    fun removingAnAccountDropsItsChoiceAndNoOtherOne() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            val behavior =
                MailBehaviorState(
                    initial = MailBehavior(keepMail = mapOf("ada" to KeepMail.Year, "bob" to KeepMail.Month)),
                )

            MailServices(logins, host = MailPlatform(savedBehavior = { behavior })).accounts.remove("ada")

            assertEquals(mapOf("bob" to KeepMail.Month), behavior.behavior.keepMail)
        }

    @Test
    fun removingAnAccountClearsWhatTheWebViewCachedFromMail() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            var cleared = 0

            MailServices(logins, host = MailPlatform(clearWebCache = { cleared++ })).accounts.remove("ada")

            assertTrue(cleared > 0)
        }

    @Test
    fun removingAnAccountDeletesItsDownloadedFilesEvenKeptOnes() =
        runTest {
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            val downloads = InMemoryDownloadFolder()
            listOf("ada", "bob").forEach { login ->
                val key = StoredKey(storedName(login), "file")
                downloads.write(key, "report.pdf") { append -> append(byteArrayOf(1)) }
                downloads.setKept(key, kept = true)
            }

            MailServices(logins, stores = MailDeviceStores(downloads = downloads)).accounts.remove("ada")

            assertEquals(listOf(storedName("bob")), downloads.entries().map { it.key.group })
        }

    @Test
    fun trimmingDropsDownloadsUnusedForAWeekUnlessKept() =
        runTest {
            val now = Instant.parse("2026-10-18T12:00:00Z")
            var clock = (now - 8.days).toEpochMilliseconds()
            val downloads = InMemoryDownloadFolder { clock }
            val old = StoredKey(storedName("ada"), "old")
            val keptFile = StoredKey(storedName("ada"), "kept")
            for (key in listOf(old, keptFile)) downloads.write(key, "file.pdf") { append -> append(byteArrayOf(1)) }
            downloads.setKept(keptFile, kept = true)
            clock = (now - 6.days).toEpochMilliseconds()
            downloads.write(StoredKey(storedName("ada"), "recent"), "file.pdf") { append -> append(byteArrayOf(1)) }

            MailServices(stores = MailDeviceStores(downloads = downloads)).trimCache(now)

            assertEquals(setOf("kept", "recent"), downloads.entries().map { it.key.id }.toSet())
        }

    @Test
    fun mailStaysAsLongAsAFileOfItIsKeptOffline() =
        runTest {
            val now = Instant.parse("2026-10-18T12:00:00Z")
            val logins = InMemoryLoginStore()
            logins.save(JmapLogin("ada", "https://mail.example.org/jmap/session", "ada@example.org", "Ada"), "secret")
            val cache = InMemoryMailCache()
            cache.write("ada") {
                listOf("kept", "opened").forEach { blob ->
                    val file = """{"blobId": "$blob", "name": "report.pdf"}"""
                    val email = """{"id": "$blob", "receivedAt": "2025-10-18T12:00:00Z", "attachments": [$file]}"""
                    put(CacheKind.Body, blob, email, (now - 365.days).toEpochMilliseconds())
                }
            }
            val downloads = InMemoryDownloadFolder { now.toEpochMilliseconds() }
            val keys = listOf("kept", "opened").map { StoredKey(storedName("ada"), storedName("$it/report.pdf")) }
            keys.forEach { key -> downloads.write(key, "report.pdf") { append -> append(byteArrayOf(1)) } }
            downloads.setKept(keys.first(), kept = true)
            val services = MailServices(logins, stores = MailDeviceStores(cache = cache, downloads = downloads))

            services.trimCache(now)
            assertEquals(setOf("kept"), cache.readAll("ada", CacheKind.Body).keys)

            downloads.delete(keys.first())
            services.trimCache(now)
            assertEquals(emptySet(), cache.readAll("ada", CacheKind.Body).keys)
        }

    private fun services(
        cache: MailCache,
        behavior: MailBehavior = MailBehavior(),
    ): MailServices {
        val state = MailBehaviorState(initial = behavior)
        return MailServices(
            stores = MailDeviceStores(cache = cache),
            host = MailPlatform(savedBehavior = { state }),
        )
    }
}
