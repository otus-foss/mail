package com.otusfoss.mail

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.PhoneCalendar
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.minutes

/**
 * Hands a new event to the calendar app on the phone, which needs no calendar permission. The
 * manifest's `queries` entry lets Mail see whether there is one.
 */
class AndroidPhoneCalendar(
    private val context: Context,
) : PhoneCalendar {
    override fun canOpen(): Boolean = newEvent().resolveActivity(context.packageManager) != null

    override fun open(
        title: String,
        span: DateSpan,
    ): Boolean =
        try {
            context.startActivity(filled(title, span))
            true
        } catch (expected: ActivityNotFoundException) {
            false
        } catch (expected: SecurityException) {
            // Work profiles and restricted users can forbid opening the other app.
            false
        }

    private fun newEvent() =
        Intent(Intent.ACTION_INSERT).setDataAndType(CalendarContract.Events.CONTENT_URI, EVENT_TYPE)

    private fun filled(
        title: String,
        span: DateSpan,
    ): Intent {
        val (begin, end) = span.bounds()
        return newEvent()
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, begin)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, end)
            .putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, span is DateSpan.Days)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private companion object {
        const val EVENT_TYPE = "vnd.android.cursor.dir/event"
    }
}

/** Where this span starts and ends, in milliseconds. Android counts whole days from midnight in UTC. */
private fun DateSpan.bounds(): Pair<Long, Long> =
    when (this) {
        is DateSpan.Timed -> {
            val starts = start.toInstant(zone)
            starts.toEpochMilliseconds() to (starts + minutes.minutes).toEpochMilliseconds()
        }

        is DateSpan.Days -> {
            val after = firstDay.plus(days, DateTimeUnit.DAY)
            firstDay.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds() to
                after.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
        }
    }
