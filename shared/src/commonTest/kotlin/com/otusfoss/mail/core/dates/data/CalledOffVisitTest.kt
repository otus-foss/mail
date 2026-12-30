package com.otusfoss.mail.core.dates.data

import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.TrimCutoffs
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

/** What a newer mail takes back in words, from the mails' text to the date a conversation shows. */
class CalledOffVisitTest {
    private val cache = InMemoryMailCache()
    private val invited = "Your appointment is on 12 March 2027."

    private fun words(
        text: String,
        verified: Boolean = true,
    ) = shopMail("newer", text, verified, "Hello")

    /** The day a conversation of [older], an invitation unless said otherwise, and then [newer] shows. */
    private suspend fun shown(
        newer: EmailObject,
        older: EmailObject = shopMail("older", invited, subject = "Hello"),
    ): LocalDate? {
        val mails = listOf(newer, older)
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
    fun aCancellationOfAnotherDayLeavesTheOlderMailsDate() =
        runTest {
            assertEquals(LocalDate(2027, 3, 12), shown(words("Your appointment on 19 March 2027 was cancelled.")))
        }

    @Test
    fun aCancellationOfItsDayTakesIt() =
        runTest {
            assertNull(shown(words("Your appointment on 12 March 2027 was cancelled.")))
        }

    @Test
    fun otherNewsLeavesTheInvoicesDueDate() =
        runTest {
            val invoice = shopMail("older", "Please pay by 12 March 2027.")

            assertEquals(LocalDate(2027, 3, 12), shown(words("We will be in touch."), invoice))
        }

    @Test
    fun aPaidInvoiceShowsNoDate() =
        runTest {
            val invoice = shopMail("older", "Please pay by 12 March 2027.")

            assertNull(shown(words("We have received your payment for invoice 1021."), invoice))
        }

    @Test
    fun aMoveShowsTheNewDayAndWithoutOneNothing() =
        runTest {
            val rebooked = concert("2027-03-19T20:00:00+01:00") + "<p>Your booking was moved.</p>"

            assertEquals(LocalDate(2027, 3, 19), shown(bookingMail("newer", rebooked)))
            assertNull(shown(words("Your appointment was moved. We will be in touch.")))
        }

    @Test
    fun aFlightThatIsOffStaysOffWhenTheMailSaysThereIsNoOther() =
        runTest {
            val flight =
                """{"@type":"FlightReservation","reservationNumber":"Q1","reservationFor":""" +
                    """{"flightNumber":"318","departureTime":"2027-03-12T07:10:00+01:00"}}"""
            val text = "<p>Your flight has been cancelled. You have not been rebooked.</p>"
            shown(bookingMail("newer", text + jsonLdMail(flight)))

            val found = cache.records().getValue("newer").found
            assertEquals(emptyList(), found.dates)
            assertEquals(1, found.calledOff.size)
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

            cache.trim(CacheKind.Dates, TrimCutoffs(inLate2031.toEpochMilliseconds()))

            val kept = cache.records().mapValues { (_, record) -> record.found.withdrawals }
            assertEquals(mapOf("newer" to listOf(Withdrawal(DateKind.Event)), "older" to emptyList()), kept)
        }
}
