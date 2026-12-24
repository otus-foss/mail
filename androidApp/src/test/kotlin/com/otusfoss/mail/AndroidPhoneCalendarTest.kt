package com.otusfoss.mail

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.content.IntentFilter
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import com.otusfoss.mail.core.dates.domain.DateSpan
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class AndroidPhoneCalendarTest {
    private val application = ApplicationProvider.getApplicationContext<Application>()
    private val calendar = AndroidPhoneCalendar(application)
    private val evening =
        DateSpan.Timed(LocalDateTime(2027, 3, 12, 20, 0), TimeZone.of("Europe/Zurich"), minutes = 90)

    private fun installCalendarApp() {
        val app = ComponentName("org.example.calendar", "org.example.calendar.NewEvent")
        val filter =
            IntentFilter(Intent.ACTION_INSERT).apply {
                addCategory(Intent.CATEGORY_DEFAULT)
                addDataType("vnd.android.cursor.dir/event")
            }
        shadowOf(application.packageManager).apply {
            addActivityIfNotPresent(app)
            addIntentFilterForActivity(app, filter)
        }
    }

    private fun opened(span: DateSpan): Intent {
        installCalendarApp()
        assertTrue(calendar.open("Nachtfalter, live", span))
        return shadowOf(application).nextStartedActivity
    }

    private fun Intent.time(extra: String) = Instant.fromEpochMilliseconds(getLongExtra(extra, 0))

    @Test
    fun aDateWithATimeArrivesWithItsStartAndEnd() {
        val intent = opened(evening)

        assertEquals(Intent.ACTION_INSERT, intent.action)
        assertEquals(CalendarContract.Events.CONTENT_URI, intent.data)
        assertEquals("Nachtfalter, live", intent.getStringExtra(CalendarContract.Events.TITLE))
        assertEquals(Instant.parse("2027-03-12T19:00:00Z"), intent.time(CalendarContract.EXTRA_EVENT_BEGIN_TIME))
        assertEquals(Instant.parse("2027-03-12T20:30:00Z"), intent.time(CalendarContract.EXTRA_EVENT_END_TIME))
        assertFalse(intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, true))
    }

    @Test
    fun wholeDaysRunFromMidnightToMidnightInUtc() {
        val intent = opened(DateSpan.Days(LocalDate(2027, 3, 27), days = 3))

        assertEquals(Instant.parse("2027-03-27T00:00:00Z"), intent.time(CalendarContract.EXTRA_EVENT_BEGIN_TIME))
        assertEquals(Instant.parse("2027-03-30T00:00:00Z"), intent.time(CalendarContract.EXTRA_EVENT_END_TIME))
        assertTrue(intent.getBooleanExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, false))
    }

    @Test
    fun withoutACalendarAppNothingIsOfferedAndNothingCrashes() {
        shadowOf(application).checkActivities(true)

        assertFalse(calendar.canOpen())
        assertFalse(calendar.open("Nachtfalter, live", evening))
        assertNull(shadowOf(application).nextStartedActivity)
    }

    @Test
    fun aCalendarAppIsFound() {
        installCalendarApp()

        assertTrue(calendar.canOpen())
    }
}
