package com.otusfoss.mail.core.reminders.data

import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.mail.core.reminders.domain.ReminderReturn
import com.otusfoss.mail.core.reminders.domain.ReminderStore
import com.otusfoss.mail.core.reminders.domain.drop
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class DeviceRemindersTest {
    private val memory = InMemoryStringMapStore()
    private val wakes = mutableListOf<Instant>()
    private val noon = Instant.parse("2026-10-16T12:00:00Z")
    private val lunch = reminder("m1", noon)

    private fun reminders() = DeviceReminders(DeviceStore(memory, ReminderStore), wakes::add)

    @Test
    fun aRestartKeepsWhatWaitsAndWhatCameBack() =
        runTest {
            val back = reminder("m2", noon).copy(back = ReminderReturn(noon.toEpochMilliseconds(), inInbox = true))
            reminders().apply {
                set(lunch)
                set(back)
            }
            assertEquals(setOf(lunch, back), reminders().load().values.toSet())
        }

    @Test
    fun settingTheSameOneTwiceChangesNothing() =
        runTest {
            val reminders = reminders()
            reminders.set(lunch)
            reminders.set(lunch)
            assertEquals(listOf(lunch), reminders.load().values.toList())
            assertEquals(listOf(noon), wakes)
        }

    @Test
    fun aNewTimeReplacesTheEarlierOne() =
        runTest {
            val reminders = reminders()
            val later = reminder("m1", noon + 5.hours)
            reminders.set(lunch)
            reminders.set(later)
            assertEquals(listOf(later), reminders.load().values.toList())
            assertEquals(noon + 5.hours, wakes.last())
        }

    @Test
    fun thePlatformIsAlwaysAskedForTheOneDueNext() =
        runTest {
            val reminders = reminders()
            reminders.set(reminder("m2", noon + 1.hours))
            reminders.set(lunch)
            reminders.drop(lunch.mail)
            assertEquals(listOf(noon + 1.hours, noon, noon + 1.hours), wakes)
        }

    @Test
    fun aRemovedAccountTakesOnlyItsOwnReminders() =
        runTest {
            val reminders = reminders()
            val work = reminder("m1", noon, loginId = "work")
            reminders.set(lunch)
            reminders.set(work)
            reminders.removing(lunch.loginId)
            assertEquals(listOf(work), reminders().load().values.toList())
        }

    @Test
    fun aReminderFollowsItsDraftToANewCopy() =
        runTest {
            val reminders = reminders()
            reminders.set(lunch)
            reminders.change(lunch.mail) { it.copy(emailId = "m9") }
            assertEquals(
                setOf("m9"),
                reminders
                    .load()
                    .keys
                    .map { it.emailId }
                    .toSet(),
            )
        }
}
