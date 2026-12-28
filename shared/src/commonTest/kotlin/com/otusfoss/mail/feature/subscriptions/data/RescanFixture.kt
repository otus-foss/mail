package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionLoad
import com.otusfoss.mail.testing.FakeDrafts
import kotlinx.coroutines.flow.last
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** A device whose loads tests compare with a scan that starts from nothing. */
open class RescanFixture {
    internal val server = NewsletterServer().apply { ignoresHeaders = true }
    internal val cache = InMemoryMailCache()
    protected var now = Instant.parse("2026-12-22T00:00:00Z")
    private val clock =
        object : Clock {
            override fun now() = now
        }
    private val domains = AvatarDomainResolver { host -> host.split('.').takeLast(2).joinToString(".") }

    internal suspend fun load(cache: MailCache = this.cache): SubscriptionLoad =
        JmapSubscriptions(
            server.connections(),
            cache,
            Mailboxes(cache),
            ServerSites(domains),
            FakeDrafts(),
            domains,
            clock,
        ) { TimeZone.UTC }.load().last()

    protected suspend fun assertSameAsAFirstLoad() = assertEquals(load(InMemoryMailCache()).rows(), load().rows())

    internal fun SubscriptionLoad.rows() =
        found.map { row ->
            listOf(
                row.key,
                row.name,
                row.addresses,
                row.leavable?.message?.emailId,
                row.mails.map { it.message.emailId },
            )
        }

    /** Mail [number], as many days back as its number up to a year; every third is a newsletter. */
    protected fun mail(
        number: Int,
        id: String = "m$number",
        daysAgo: Int = number % 360,
        box: String = "a",
    ) = newsletterMail(
        id = id,
        day = LocalDate(2026, 12, 21).plus(-daysAgo, DateTimeUnit.DAY).toString(),
        from = "n${number % 7}@example.org",
        name = "News ${number % 7}",
        leave = "https://example.org/$number".takeIf { number % 3 == 0 },
        box = box,
    )

    protected fun remove(id: String) = server.emails.removeAll { "\"id\": \"$id\"" in it }
}
