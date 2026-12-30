package com.otusfoss.mail.app

import com.otusfoss.core.designsystem.shared.feedback.components.ToastState
import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.data.testSuffixes
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.presentation.DateEvents
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.feature.inbox.data.TICKET_DAY
import com.otusfoss.mail.feature.inbox.data.TICKET_FOLDERS
import com.otusfoss.mail.feature.inbox.data.ticket
import com.otusfoss.mail.feature.inbox.data.ticketsOnTop
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import com.otusfoss.mail.feature.inbox.presentation.RowDates
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.FakeListDates
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import com.otusfoss.mail.testing.stalwartLike
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime

/** What a few thousand dated mails cost the start of the app and a long list. */
class DatedListScaleTest {
    /** 3,000 mails with a ticket each, two of them in the list for today and one filed away. */
    private val records =
        (1..3_000).associate { "d$it" to ticket(day = 20 + it % 8) } +
            mapOf("m1" to ticket(10), "m2" to ticket(11), "old" to ticket(10))

    @Test
    fun aStartLoadsSavedDatesWellWithinTwoSeconds() =
        runTest {
            val cache = InMemoryMailCache()
            cache.write(ADA_LOGIN.id) {
                records.forEach { (id, record) -> putObject(CacheKind.Dates, id, DateRecord.serializer(), record) }
            }
            val services =
                MailServices(
                    adaLogins(),
                    stores = MailDeviceStores(cache = cache),
                    main = Dispatchers.Unconfined,
                    domains = testSuffixes(),
                    createClient = { JmapClient(stalwartLike()) },
                )

            val taken = measureTime { services.dates.load() }

            assertTrue(taken < 2.seconds, "took $taken")
        }

    @Test
    fun aListOfFiveHundredRowsIsPlacedAndDrawnAtOnce() =
        runTest {
            val emails = (1..500).map { emailAt("m$it", it % 24) } + emailAt("old", 1, "r")
            val plain = FakeMailServer(TICKET_FOLDERS, emails.joinToString()).source(adaLogins(), limit = 500)
            val rows = plain.messages(MailScope.Inbox, MailQuery())
            val loaded =
                object : MailSource by plain {
                    override suspend fun messages(
                        scope: MailScope,
                        query: MailQuery,
                    ): InboxSnapshot = rows
                }
            val dates = FakeListDates { add(ADA_LOGIN.id, records) }
            val source = ticketsOnTop(loaded, dates)
            val first = source.messages(MailScope.Inbox, MailQuery())
            assertEquals(listOf("m1", "old", "m2"), first.messages.take(3).map { it.emailId })

            val placing = measureTime { repeat(20) { source.messages(MailScope.Inbox, MailQuery()) } } / 20
            val rowDates = RowDates(DateEvents(dates.kept), ToastState(), emptyMap())
            val drawing = measureTime { repeat(20) { rows.messages.forEach { rowDates.of(it, TICKET_DAY) } } } / 20

            assertTrue(placing < 200.milliseconds, "placing took $placing")
            assertTrue(drawing < 100.milliseconds, "drawing took $drawing")
        }
}
