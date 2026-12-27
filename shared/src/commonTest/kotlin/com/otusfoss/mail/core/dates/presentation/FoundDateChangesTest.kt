package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.snapshots.Snapshot
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.MailDateStore
import com.otusfoss.mail.core.dates.domain.Withdrawal
import com.otusfoss.mail.core.dates.domain.leg
import com.otusfoss.mail.core.dates.domain.record
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.storage.DeviceStore
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** A choice of the user's is not news from the mail, so the Upcoming page loads once for it. */
@OptIn(ExperimentalCoroutinesApi::class)
class FoundDateChangesTest {
    private val dates = MailDates(DeviceStore(InMemoryStringMapStore(), MailDateStore))
    private val ticket = MessageKey("ada", "ticket")
    private var found = 0

    private fun TestScope.settle() {
        Snapshot.sendApplyNotifications()
        runCurrent()
    }

    private fun read(
        id: String,
        day: Int,
    ) = dates.add("ada", mapOf(id to record(1, leg(day))))

    @Test
    fun onlyWhatMailSaysCountsAsFound() =
        runTest {
            read("ticket", 12)
            backgroundScope.launch { dates.foundChangesFrom(LocalDate(2027, 1, 1)).collect { found++ } }
            settle()

            val undo = dates.remove(ticket)
            settle()
            undo()
            settle()
            assertEquals(0, found)

            read("flight", 13)
            settle()
            assertEquals(1, found)
        }

    @Test
    fun aMailThatOnlyCallsAVisitOffCountsToo() =
        runTest {
            read("ticket", 12)
            backgroundScope.launch { dates.foundChangesFrom(LocalDate(2027, 1, 1)).collect { found++ } }
            settle()

            val off = FoundDates(withdrawals = listOf(Withdrawal(DateKind.Event)))
            dates.add("ada", mapOf("off" to record(2).copy(found = off)))
            settle()

            assertEquals(1, found)
        }

    @Test
    fun aNewerMailCountsAlsoWhenItsDayIsOver() =
        runTest {
            read("ticket", 12)
            backgroundScope.launch { dates.foundChangesFrom(LocalDate(2027, 3, 10)).collect { found++ } }
            settle()

            dates.add("ada", mapOf("newer" to record(2, leg(5, booking = null))))
            settle()

            assertEquals(1, found)
        }
}
