package com.otusfoss.mail.feature.inbox.data

import com.otusfoss.mail.core.messages.domain.threadMailboxes
import com.otusfoss.mail.core.settings.domain.InboxContents
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.presentation.mailScope
import com.otusfoss.mail.testing.FakeMailServer
import com.otusfoss.mail.testing.adaLogins
import com.otusfoss.mail.testing.emailAt
import com.otusfoss.mail.testing.source
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

/** A clock that is set back shows one hour twice, where the clock time does not tell which mail came last. */
class RepeatedHourTest {
    @Test
    fun aConversationFromTwoFoldersKeepsItsMailInTheOrderItArrived() =
        runTest {
            // Zurich sets its clock back at 01:00 UTC: 00:30 UTC reads 02:30, and 01:10 UTC reads 02:10.
            val first = emailAt("first", 0).replace("2026-10-18T00:00:00Z", "2026-10-25T00:30:00Z")
            val second =
                emailAt("second", 1, "z")
                    .replace("2026-10-18T01:00:00Z", "2026-10-25T01:10:00Z")
                    .replace("t-second", "t-first")
            val server = FakeMailServer(TICKET_FOLDERS, "$first, $second")
            val source = server.source(adaLogins(), zone = TimeZone.of("Europe/Zurich"))

            val row = source.messages(InboxContents(archive = true).mailScope(), MailQuery()).messages.single()

            assertEquals(listOf("second", "first"), row.threadMailboxes.keys.toList())
        }
}
