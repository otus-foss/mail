package com.otusfoss.mail.core.reminders.domain

import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.testing.FakeReminders
import com.otusfoss.mail.testing.noReplyReminder
import com.otusfoss.mail.testing.reminder
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class RepliedRemindersTest {
    private val noon = Instant.parse("2026-11-06T12:00:00Z")
    private val reminders = FakeReminders()
    private val asked = mutableListOf<String>()
    private val ended = mutableListOf<String>()
    private var finding = ReplyFinding.Replied
    private val lookup =
        ReplyLookup { mail, _ ->
            asked += mail.emailId
            finding
        }

    private suspend fun check() = RepliedReminders(reminders, lookup, { noon }).check { ended += it.emailId }

    private suspend fun kept() = reminders.load().values.map { it.emailId }

    private suspend fun setReturned() {
        val back = ReminderReturn(noon.toEpochMilliseconds(), inInbox = false, opened = true)
        reminders.set(noReplyReminder("back", noon).copy(back = back))
    }

    @Test
    fun aReplyEndsAReminderThatWaitsAndOneThatCameBack() =
        runTest {
            reminders.set(noReplyReminder("waiting", noon + 1.days))
            setReturned()
            check()
            assertTrue(kept().isEmpty())
            assertEquals(listOf("waiting", "back"), ended)
        }

    @Test
    fun nothingChangesWithoutAReplyOrAnAnswerFromTheServer() =
        runTest {
            reminders.set(noReplyReminder("waiting", noon + 1.days))
            setReturned()
            finding = ReplyFinding.NoReply
            check()
            finding = ReplyFinding.Unknown
            check()
            assertEquals(listOf("waiting", "back"), kept())
        }

    @Test
    fun onlyMailThatWentAndWaitsForAReplyIsLookedUp() =
        runTest {
            reminders.set(reminder("asked", noon + 1.days))
            reminders.set(noReplyReminder("scheduled", noon + 7.days + 1.hours))
            check()
            assertTrue(asked.isEmpty())
            assertEquals(listOf("asked", "scheduled"), kept())
        }

    @Test
    fun aReminderSetWhileTheServerWasAskedStays() =
        runTest {
            val new = reminder("e9", noon + 2.days)
            reminders.set(noReplyReminder("e9", noon + 1.days))
            val asking =
                ReplyLookup { _, _ ->
                    reminders.set(new)
                    ReplyFinding.Replied
                }
            RepliedReminders(reminders, asking, { noon }).check { }
            assertEquals(listOf(new), reminders.set)
        }

    @Test
    fun eachLoginIsAskedOnceAndOneThatFailsKeepsItsReminders() =
        runTest {
            val asked = mutableListOf<Pair<String, List<String>>>()
            val asking =
                object : ReplyLookup by lookup {
                    override suspend fun findAll(
                        loginId: String,
                        waiting: Map<MessageKey, ReminderReason.NoReply>,
                    ): Map<MessageKey, ReplyFinding> {
                        asked += loginId to waiting.keys.map { it.emailId }
                        return waiting.mapValues {
                            if (loginId ==
                                "ada"
                            ) {
                                ReplyFinding.Replied
                            } else {
                                ReplyFinding.Unknown
                            }
                        }
                    }
                }
            reminders.set(noReplyReminder("e1", noon + 1.days))
            reminders.set(noReplyReminder("e1", noon + 1.days, loginId = "work"))
            reminders.set(noReplyReminder("e2", noon + 1.days))
            RepliedReminders(reminders, asking, { noon }).check { ended += it.emailId }
            assertEquals(listOf("ada" to listOf("e1", "e2"), "work" to listOf("e1")), asked)
            assertEquals(listOf("e1", "e2"), ended)
            assertEquals(listOf("work"), reminders.set.map { it.loginId })
        }
}
