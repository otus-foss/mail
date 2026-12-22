package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.Withdrawal
import com.otusfoss.mail.core.dates.domain.conversationDate
import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A visit a newer mail calls off in words, from the mails' text to the date a conversation shows. */
class CalledOffVisitTest {
    private val cache = InMemoryMailCache()
    private val invited = "Your appointment is on 12 March 2027."

    private fun words(
        text: String,
        verified: Boolean = true,
    ) = shopMail("newer", text, verified, "Hello")

    /** The day a conversation of an invitation and then [newer] shows. */
    private suspend fun shown(newer: EmailObject): LocalDate? {
        val mails = listOf(newer, shopMail("older", invited, subject = "Hello"))
        val dates = MailDates()
        dates.add("ada", dateRecords(cache).read(cache, "ada", mails))
        val inbox = MailboxRole.Inbox
        return conversationDate(
            mails.map { MessageKey("ada", it.id) to setOf(inbox.wire) },
            mapOf(inbox.wire to MessageFolder(inbox.wire, listOf(inbox.title), inbox)),
            LocalDate(2027, 1, 24),
            dates::speaksFor,
        ) { dates[it] }?.date?.day
    }

    @Test
    fun aCancellationWithoutADayTakesTheOlderMailsDate() =
        runTest {
            assertNull(shown(words("Your appointment has been cancelled.")))
        }

    @Test
    fun aMoveShowsTheNewDayAndWithoutOneNothing() =
        runTest {
            val rebooked = concert("2027-03-19T20:00:00+01:00") + "<p>Your booking was moved.</p>"

            assertEquals(LocalDate(2027, 3, 19), shown(bookingMail("newer", rebooked)))
            assertNull(shown(words("Your appointment was moved. We will be in touch.")))
        }

    @Test
    fun anUnverifiedSenderTakesNothingBack() =
        runTest {
            val cancellation = words("Your appointment has been cancelled.", verified = false)

            assertEquals(LocalDate(2027, 3, 12), shown(cancellation))
            assertEquals(FoundDates(), cache.records().getValue("newer").found)
        }

    @Test
    fun theRecordStaysAsLongAsTheVisitCouldBeAhead() =
        runTest {
            shown(words("Your appointment has been cancelled."))
            val inLate2031 = LocalDate(2031, 12, 1).atStartOfDayIn(TimeZone.currentSystemDefault())

            cache.trim(CacheKind.Dates, inLate2031.toEpochMilliseconds())

            val kept = cache.records().mapValues { (_, record) -> record.found.withdrawals }
            assertEquals(mapOf("newer" to listOf(Withdrawal(DateKind.Event)), "older" to emptyList()), kept)
        }
}
