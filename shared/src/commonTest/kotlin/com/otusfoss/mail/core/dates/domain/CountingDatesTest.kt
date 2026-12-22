package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MessageFolder
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CountingDatesTest {
    private val today = LocalDate(2027, 1, 24)

    private val folders =
        (
            MailboxRole.entries.map { MessageFolder(it.wire, listOf(it.title), it) } +
                MessageFolder("own", listOf("Bills"))
        ).associateBy { it.id }

    private fun date(
        day: Int,
        kind: DateKind = DateKind.Due,
        hour: Int? = null,
    ) = MailDate(kind, LocalDate(2027, 1, day), hour?.let { LocalTime(it, 0) }, source = DateSource.Booking)

    private fun named(date: MailDate?) =
        date?.let { listOfNotNull(it.kind.name, "${it.day.day}", it.time?.hour?.toString()).joinToString(" ") }

    @Test
    fun aDateThatIsOverDoesNotCountAndTodaysDoes() {
        assertNull(listOf(date(23)).counting(today))
        assertEquals("Due 24", named(listOf(date(23), date(24)).counting(today)))
        assertNull(emptyList<MailDate>().counting(today))
    }

    @Test
    fun theSoonestDateComingCountsWhateverTheOrderItWasReadIn() {
        val legs = listOf(date(30, DateKind.Event, 9), date(26, DateKind.Event, 18), date(20, DateKind.Event, 7))

        assertEquals("Event 26 18", named(legs.counting(today)))
        assertEquals("Event 30 9", named(legs.counting(LocalDate(2027, 1, 27))))
    }

    @Test
    fun onOneDayNoTimeComesFirstThenTheTimeThenATrialsEndBeforeARenewal() {
        val sameDay = listOf(date(29, DateKind.Event, 20), date(29, DateKind.Event, 8), date(29))

        assertEquals("Due 29", named(sameDay.counting(today)))
        assertEquals("Event 29 8", named(sameDay.dropLast(1).counting(today)))
        assertEquals(
            "TrialEnd 29",
            named(listOf(date(29, DateKind.Renewal), date(29, DateKind.TrialEnd)).counting(today)),
        )
    }

    @Test
    fun mailCountsInEveryMailboxButTheQuietOnes() {
        val counted = folders.keys.filter { countsForDates(setOf(it), folders) }

        assertEquals(listOf("inbox", "archive", "own"), counted)
    }

    @Test
    fun oneMailboxThatIsNotQuietIsEnoughButSpamIsNot() {
        assertEquals(true, countsForDates(setOf("sent", "inbox"), folders))
        assertEquals(true, countsForDates(setOf("trash", "own"), folders))
        assertEquals(false, countsForDates(setOf("inbox", "junk"), folders))
        assertEquals(false, countsForDates(setOf("sent", "trash"), folders))
        assertEquals(false, countsForDates(emptySet(), folders))
        assertEquals(false, countsForDates(setOf("gone"), folders), "A folder nobody knows says nothing")
    }

    private fun conversation(vararg mails: Pair<String, Set<String>>) = mails.map { mailOf(it.first) to it.second }

    private fun dated(vararg dates: Pair<String, MailDate>): (MessageKey) -> List<MailDate> {
        val byId = dates.groupBy({ it.first }, { it.second })
        return { byId[it.emailId].orEmpty() }
    }

    @Test
    fun aConversationNamesTheDateOfItsNewestMailThatCountsAndHasOne() {
        val mails =
            conversation(
                "reply" to setOf("sent"),
                "spam" to setOf("inbox", "junk"),
                "thanks" to setOf("inbox"),
                "moved" to setOf("inbox"),
                "first" to setOf("archive"),
            )
        val dates =
            dated(
                "reply" to date(25),
                "spam" to date(26),
                "moved" to date(30),
                "first" to date(27),
            )

        val found = conversationDate(mails, folders, today, dates)

        assertEquals(mailOf("moved") to "Due 30", found?.mail to named(found?.date))
    }

    @Test
    fun aNewerMailWhoseDateIsOverLeavesTheOlderOnesDate() {
        val mails = conversation("new" to setOf("inbox"), "old" to setOf("inbox"))

        val found = conversationDate(mails, folders, today, dated("new" to date(20), "old" to date(28)))

        assertEquals(mailOf("old"), found?.mail)
    }

    @Test
    fun aConversationWithoutADateNamesNone() {
        assertNull(conversationDate(conversation("a" to setOf("inbox")), folders, today, dated()))
        assertNull(conversationDate(emptyList(), folders, today, dated()))
    }
}
