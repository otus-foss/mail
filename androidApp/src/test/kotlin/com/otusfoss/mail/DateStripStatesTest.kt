package com.otusfoss.mail

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.otusfoss.mail.core.dates.domain.DateKind
import com.otusfoss.mail.core.dates.domain.DateSource
import com.otusfoss.mail.core.dates.domain.MailDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Each state of the strip in frames 10 and 16 of the designs that has no button. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DateStripStatesTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private var today by mutableStateOf(DateScene.today)

    private fun shows(text: String) = compose.waitForNode(hasText(text))

    @Test
    fun aDueDateCountsDownToItsDayAndARenewalAndATrialAreNamed() {
        val bill = DateScene.bill
        val dates = mailDates("bill" to DateScene.due)
        compose.showDated(bill, dateContext(listOf(bill), dates, { today }))

        compose.runOnUiThread { today = LocalDate(2027, 1, 28) }
        shows("Tomorrow")
        compose.screenshot("read/date_due_tomorrow")
        compose.runOnUiThread { today = DateScene.friday }
        shows("Today")
        compose.screenshot("read/date_due_today")

        compose.runOnUiThread {
            today = DateScene.today
            dates.keep("bill", MailDate(DateKind.Renewal, LocalDate(2027, 2, 3), source = DateSource.Booking))
        }
        shows("Renews Wed 3 Feb")
        shows("In 10 days")
        compose.screenshot("read/date_renewal")
        compose.runOnUiThread {
            dates.keep("bill", MailDate(DateKind.TrialEnd, LocalDate(2027, 2, 1), source = DateSource.Booking))
        }
        shows("Trial ends Mon 1 Feb")
        shows("In 8 days")
        compose.screenshot("read/date_trial")
    }

    @Test
    fun theReturnFlightShowsOnceTheFirstHasLeft() {
        val ticket = DateScene.ticket
        val dates = mailDates()
        dates.keep("ticket", flight(LocalDate(2027, 2, 15), LocalTime(7, 5)), flight(LocalDate(2027, 2, 23), RETURN))
        compose.showDated(ticket, dateContext(listOf(ticket), dates, { today }))

        compose.runOnUiThread { today = LocalDate(2027, 2, 19) }

        shows("Tue 23 Feb, 18:20")
        shows("In 4 days")
        compose.screenshot("read/date_return_flight")
    }

    private fun flight(
        day: LocalDate,
        time: LocalTime,
    ) = MailDate(DateKind.Event, day, time, source = DateSource.Booking)

    private companion object {
        val RETURN = LocalTime(18, 20)
    }
}
