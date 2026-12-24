package com.otusfoss.mail

import androidx.compose.ui.test.assertLeftPositionInRootIsEqualTo
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import com.otusfoss.mail.app.App
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import com.otusfoss.mail.core.messages.domain.MailAction
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import com.otusfoss.mail.core.settings.domain.ActionBehavior
import com.otusfoss.mail.core.settings.domain.MailBehavior
import com.otusfoss.mail.core.settings.domain.SidebarBehavior
import com.otusfoss.mail.core.settings.domain.SidebarPin
import com.otusfoss.mail.core.settings.presentation.MailBehaviorState
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus
import kotlinx.datetime.todayIn
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Clock

/** A swipe on an Upcoming row, which stays on the page, so its action can take itself away. */
@RunWith(RobolectricTestRunner::class)
class UpcomingSwipeTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val server = FakeFolderServer()

    @Test
    fun aSwipeToArchiveLeavesTheRowAtRest() {
        openUpcoming()
        compose.waitForNode(offers("Archive"))
        val row = compose.onNodeWithText("Welcome")
        val rest = row.getUnclippedBoundsInRoot().left

        row.performTouchInput { swipeRight() }
        compose.waitFor { server.calls.any { "Email/set" in it } }
        compose.waitForIdle()

        row.assertLeftPositionInRootIsEqualTo(rest)
    }

    /** The app opening on Upcoming, with the inbox mail due in five days and Archive on a swipe. */
    private fun openUpcoming() {
        server.folders += """{"id": "x", "name": "Archive", "role": "archive"}"""
        val services = server.services()
        val today = Clock.System.todayIn(TimeZone.currentSystemDefault())
        val due = MailDate(DateKind.Due, today.plus(DatePeriod(days = 5)), source = DateSource.Booking)
        services.dates.kept.change(MessageKey("ada", "m1"), due, due)
        val behavior =
            MailBehavior(
                actions = ActionBehavior(startToEnd = MailAction.Archive),
                sidebar = SidebarBehavior(startPage = SidebarPin.Upcoming),
            )
        compose.show { App(services = services, behaviorState = MailBehaviorState(initial = behavior)) }
    }
}
