package com.otusfoss.mail

import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.otusfoss.core.dateformat.currentLocalDate
import com.otusfoss.core.designsystem.theme.OtusTheme
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailLocation
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.ReceivedAt
import com.otusfoss.mail.core.messages.presentation.MailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalMailClock
import com.otusfoss.mail.core.messages.presentation.components.LocalToday
import com.otusfoss.mail.core.messages.presentation.components.mailHasPassed
import com.otusfoss.mail.core.messages.presentation.components.mailToday
import com.otusfoss.mail.feature.inbox.presentation.RowLook
import com.otusfoss.mail.feature.inbox.presentation.screens.InboxScreen
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class MailClockScreenTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private var time = Instant.parse("2026-10-31T23:50:00Z")
    private val clock = MailClock({ time }, { TimeZone.UTC })

    @Test
    fun readersRecomposeOnlyWhenTheirAnswerChanges() {
        var dayDraws = 0
        var passedDraws = 0
        val end = Instant.parse("2026-10-31T23:55:00Z")
        compose.show {
            CompositionLocalProvider(LocalMailClock provides clock) {
                Shown({ "Day ${mailToday()}" }) { dayDraws++ }
                Shown({ if (mailHasPassed(end)) "Over" else "Running" }) { passedDraws++ }
            }
        }
        compose.waitForIdle()

        tick("2026-10-31T23:54:00Z")
        assertEquals(1 to 1, dayDraws to passedDraws)
        tick("2026-10-31T23:55:00Z")
        compose.onNodeWithText("Over").assertExists()
        assertEquals(1 to 2, dayDraws to passedDraws)
        tick("2026-11-01T00:00:00Z")
        compose.onNodeWithText("Day 2026-11-01").assertExists()
        assertEquals(2 to 2, dayDraws to passedDraws)
    }

    @Test
    fun aPinnedDayWinsAndWithoutAClockTheDeviceAnswers() {
        compose.show {
            CompositionLocalProvider(LocalMailClock provides clock, LocalToday provides PinnedToday) {
                Shown({ "Pinned ${mailToday()}" })
            }
            Shown({ "Device ${mailToday()}" })
            Shown({ if (mailHasPassed(Instant.parse("2000-01-01T00:00:00Z"))) "Over" else "Running" })
        }

        compose.onNodeWithText("Pinned $PinnedToday").assertExists()
        compose.onNodeWithText("Device ${currentLocalDate()}").assertExists()
        compose.onNodeWithText("Over").assertExists()
    }

    @Test
    fun aLongListWorksOutItsRowsAgainAtMidnightAndAtNoOtherTick() {
        val lookups = CountingFolders()
        val messages = (1..ROWS).map { message(it, clock.today) }
        compose.show {
            CompositionLocalProvider(LocalMailClock provides clock) {
                OtusTheme {
                    InboxScreen(messages, context = inboxContext { rowLook = RowLook(junk = lookups) })
                }
            }
        }
        compose.waitForIdle()
        val worked = lookups.count
        compose.onAllNodesWithText("10:30")[0].assertExists()

        (51..59).forEach { tick("2026-10-31T23:$it:00Z") }
        assertEquals(worked, lookups.count)

        tick("2026-11-01T00:00:00Z")
        assertEquals(worked + ROWS, lookups.count)
        compose.onAllNodesWithText("Yesterday")[0].assertExists()
    }

    private fun tick(to: String) {
        compose.runOnIdle {
            time = Instant.parse(to)
            clock.read()
        }
        compose.waitForIdle()
    }

    @Composable
    private fun Shown(
        text: @Composable () -> String,
        drawn: () -> Unit = {},
    ) {
        val shown = text()
        SideEffect(drawn)
        Text(shown)
    }

    private fun message(
        number: Int,
        received: LocalDate,
    ) = MailMessage(
        "mail-$number",
        MailSender("Sam", "sam@example.org"),
        "Note $number",
        "A walk by the lake",
        ReceivedAt(received.toString(), "10:30"),
        MailLocation("Inbox", "Work", mailboxRole = MailboxRole.Inbox),
    )

    /** Rows ask their login's junk folders once each time they are worked out, which this counts. */
    private class CountingFolders : AbstractMap<String, Set<String>>() {
        var count = 0
            private set

        override val entries: Set<Map.Entry<String, Set<String>>> = emptySet()

        override fun get(key: String): Set<String>? {
            count++
            return null
        }
    }

    private companion object {
        const val ROWS = 200
    }
}
