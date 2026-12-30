package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.testing.withinTime
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** A sender can put thousands of mails in one thread, and every row and open mail walks them. */
class ConversationDateScaleTest {
    private val inbox = MailboxRole.Inbox
    private val folders = mapOf(inbox.wire to MessageFolder(inbox.wire, listOf(inbox.title), inbox))
    private val first = LocalDate(2027, 1, 1)
    private val today = LocalDate(2100, 1, 1)

    private fun words(day: Int) =
        MailDate(DateKind.Event, first.plus(day, DateTimeUnit.DAY), source = DateSource.Words("then", 0, 2))

    /** Walks 10,000 mails, newest first, to [expected], by default none with a day still coming. */
    private fun walk(
        expected: MailDate? = null,
        mail: (Int) -> MailStatement,
    ) {
        val mails = (0 until 10_000).associate { mailOf("m$it") to mail(it) }
        withinTime(1.seconds) {
            val found =
                conversationDate(
                    mails.keys.map { it to setOf(inbox.wire) },
                    folders,
                    today,
                    speaksFor = mails::getValue,
                ) { mails.getValue(it).named }
            assertEquals(expected, found?.date)
        }
    }

    @Test
    fun aLaterBillThatSendsTheWalkToTheOldestMail() {
        val bill = MailDate(DateKind.Due, today.plus(1, DateTimeUnit.MONTH), source = DateSource.Booking)

        walk(bill) { MailStatement(named = listOf(if (it == 0) bill else words(it))) }
    }

    @Test
    fun aDayOfItsOwnInEachMail() = walk { MailStatement(named = listOf(words(it))) }

    @Test
    fun oneDayThatEveryMailRepeats() = walk { MailStatement(named = listOf(words(0), words(it + 1))) }

    @Test
    fun oneBookingThatEveryMailMoves() =
        walk {
            val date = leg(1 + it % 28)
            MailStatement(named = listOf(if (it == 0) words(0) else date), sender = RAIL)
        }

    @Test
    fun numbersThatChainEveryMailToTheNext() =
        walk {
            val numbers = listOf(leg(1, booking = "N$it|1"), leg(2, booking = "N${it + 1}|1"))
            MailStatement(named = if (it == 0) listOf(words(0)) else numbers, sender = RAIL)
        }
}
