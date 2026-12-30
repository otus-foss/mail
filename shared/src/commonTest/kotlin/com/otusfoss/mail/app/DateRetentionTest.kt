package com.otusfoss.mail.app

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.data.dateRecords
import com.otusfoss.mail.core.dates.data.shopMail
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mail.EmailObject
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

    private suspend fun read(vararg emails: EmailObject) = dateRecords(cache).read(cache, "ada", emails.toList())

    private suspend fun trim(day: String) = services.trimCache(Instant.parse("${day}T12:00:00Z"))

    /** Removes the newer bill's date, as the user does with the records read so far. */
    private suspend fun remove() {
        val dates = MailDates(store)
        dates.add("ada", dateRecords(cache).saved("ada").orEmpty())
        dates.remove(MessageKey("ada", "newer"))
    }

    /** The conversation's day on 10 June 2027, after the start-up trim of that day. */
    private suspend fun shownInJune(): LocalDate? {
        trim("2027-06-10")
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
    fun aReplacedDateStaysAwayWithATrimAfterEveryStep() =
        runTest {
            read(older)
            trim("2027-01-20")
            read(newer)
            trim("2027-02-01")

            assertNull(shownInJune())
        }

    @Test
    fun aRemovedDateStaysAwayWithATrimAfterEveryStep() =
        runTest {
            read(newer, older)
            trim("2027-01-20")
            remove()
            trim("2027-02-01")

            assertNull(shownInJune())
        }

    /** A later finder reads nothing in the newer bill, whose empty record the trim then drops. */
    @Test
    fun aRemovedDateStaysAwayOnceANewReadingFindsNothing() =
        runTest {
            read(newer, older)
            remove()
            trim("2027-02-01")
            read(shopMail("newer", "Vielen Dank."))

            assertNull(shownInJune())
        }
}
