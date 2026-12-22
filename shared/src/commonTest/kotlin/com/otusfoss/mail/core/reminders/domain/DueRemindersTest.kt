package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.reminders.data.DeviceReminders
import com.otusfoss.mail.testing.remindedMail
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class DueRemindersTest {
    private val noon = Instant.parse("2026-10-16T12:00:00Z")
    private var now = noon
    private var lookup: MailLookup = MailLookup.Found(remindedMail())
    private val wakes = mutableListOf<Instant>()
    private val shown = mutableListOf<String>()
    private val reminders = DeviceReminders(store = null)
    private val due = DueReminders(reminders, ReminderRules { lookup }, { now }, wakes::add)

    private suspend fun check() = due.check { shown += it.reminder.emailId }

    private suspend fun kept(emailId: String) = reminders.load().values.firstOrNull { it.emailId == emailId }

    @Test
    fun nothingComesBackBeforeItsTime() =
        runTest {
            reminders.set(reminder("m1", noon + 1.hours))
            check()
            assertEquals(emptyList(), shown)
            assertEquals(listOf(noon + 1.hours), wakes)
        }

    @Test
    fun aDueMailComesBackOnce() =
        runTest {
            reminders.set(reminder("m1", noon))
            List(2) { async { check() } }.awaitAll()
            check()
            assertEquals(listOf("m1"), shown)
            assertEquals(ReminderReturn(noon.toEpochMilliseconds(), inInbox = true), kept("m1")?.back)
        }

    @Test
    fun aTimeThatPassedWhileThePhoneWasOffIsDueAtTheNextCheckAndTakesItsPlaceThen() =
        runTest {
            reminders.set(reminder("late", noon + 2.hours))
            reminders.set(reminder("early", noon + 1.hours))
            now = noon + 3.days
            check()
            assertEquals(listOf("early", "late"), shown)
            assertEquals(now, kept("early")?.back?.at)
        }

    @Test
    fun aClockSetBackMakesAReminderWaitAgain() =
        runTest {
            reminders.set(reminder("m1", noon))
            now = noon - 2.hours
            check()
            assertEquals(true, kept("m1")?.waits)
            assertEquals(noon, wakes.last())
        }

    @Test
    fun deletedMailDropsItsReminderWithoutANotification() =
        runTest {
            reminders.set(reminder("m1", noon))
            lookup = MailLookup.Gone
            check()
            assertEquals(emptyList(), shown)
            assertNull(kept("m1"))
        }

    @Test
    fun mailNobodyCanLookUpNowIsTriedAgainSoon() =
        runTest {
            reminders.set(reminder("m1", noon))
            lookup = MailLookup.Unknown
            check()
            assertEquals(emptyList(), shown)
            assertEquals(noon + 15.minutes, wakes.last())
            lookup = MailLookup.Found(remindedMail(inInbox = false))
            check()
            assertEquals(false, kept("m1")?.waits)
        }

    @Test
    fun aTimeMovedWhileTheServerWasAskedStands() =
        runTest {
            val moved = reminder("m1", noon + 1.days)
            reminders.set(reminder("m1", noon))
            val asking =
                ReminderRules {
                    reminders.set(moved)
                    MailLookup.Found(remindedMail())
                }
            DueReminders(reminders, asking, { now }).check { shown += it.reminder.emailId }
            assertEquals(emptyList(), shown)
            assertEquals(moved, kept("m1"))
        }
}
