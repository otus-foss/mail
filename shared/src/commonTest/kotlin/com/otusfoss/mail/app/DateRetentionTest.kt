package com.otusfoss.mail.app

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.data.dateRecords
import com.otusfoss.mail.core.dates.data.shopMail
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertNull
import kotlin.time.Instant

/** A date a newer mail replaced, or the user removed, must not come back once the trim has run. */
class DateRetentionTest {
    private val cache = InMemoryMailCache()
    private val store = DeviceStore(InMemoryStringMapStore(), MailDateStore)
    private val services =
        MailServices(stores = MailDeviceStores(cache = cache, dates = store), main = Dispatchers.Unconfined)

    /** Two bills of January 2027: the older one is due in November, the newer one on 1 March. */
    private val older = shopMail("older", "Zahlbar bis 12. November 2027")
    private val newer = shopMail("newer", "Zahlbar bis 1. März 2027")

    private suspend fun read() = dateRecords(cache).read(cache, "ada", listOf(newer, older))

    /** The conversation's day on 10 June 2027, after the start-up trim of that day. */
    private suspend fun shownInJune(): LocalDate? {
        services.trimCache(Instant.parse("2027-06-10T12:00:00Z"))
        val dates = MailDates(store)
        dates.add("ada", dateRecords(cache).saved("ada").orEmpty())
        val inbox = MailboxRole.Inbox
        return conversationDate(
            listOf(newer, older).map { MessageKey("ada", it.id) to setOf(inbox.wire) },
            mapOf(inbox.wire to MessageFolder(inbox.wire, listOf(inbox.title), inbox)),
            LocalDate(2027, 6, 10),
            dates::speaksFor,
        ) { dates[it] }?.date?.day
    }

    @Test
    fun aReplacedDateStaysAway() =
        runTest {
            read()

            assertNull(shownInJune())
        }

    @Test
    fun aRemovedDateStaysAway() =
        runTest {
            val dates = MailDates(store)
            dates.add("ada", read())
            dates.remove(MessageKey("ada", "newer"))

            assertNull(shownInJune())
        }
}
