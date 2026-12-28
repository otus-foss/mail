package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.avatar.AvatarService
import com.otusfoss.core.avatar.avatarOptions
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.sun.management.ThreadMXBean
import kotlinx.coroutines.test.runTest
import java.lang.management.ManagementFactory
import kotlin.test.Test
import kotlin.test.assertTrue

/** Placing a batch of avatars takes memory per row, not per row and sender. */
class FeedAvatarCostTest {
    @Test
    fun eightTimesTheRowsAndSendersCostAboutEightTimesTheMemory() {
        allocatedByPlacing(senders = 100) // Loads the classes, so the first measurement does not count them.
        val small = allocatedByPlacing(senders = 100)
        val large = allocatedByPlacing(senders = 800)
        // Rows times senders would be 64 times. The compiler can only lower either number a little.
        assertTrue(large < small * 24, "100 rows allocated $small bytes, 800 rows $large")
    }

    private fun allocatedByPlacing(senders: Int): Long {
        val messages = List(senders, ::message)
        var bytes = 0L
        runTest {
            FeedAvatars(AvatarService()).resolve(messages, avatarOptions(websiteIcons = false), { true }) { edit ->
                val before = allocatedByThisThread()
                messages.map(edit)
                bytes += allocatedByThisThread() - before
            }
        }
        return bytes
    }

    private fun allocatedByThisThread(): Long =
        (ManagementFactory.getThreadMXBean() as ThreadMXBean).getThreadAllocatedBytes(Thread.currentThread().threadId())

    /** The capital letters make every lookup key a new string. */
    private fun message(index: Int) =
        MailMessage(
            "m$index",
            MailSender("Person $index", "Person$index@Example.org", "work"),
            "Subject",
            "Body",
            ReceivedAt("2026-10-05", "09:00"),
            MailLocation("Inbox", "Work"),
        )
}
