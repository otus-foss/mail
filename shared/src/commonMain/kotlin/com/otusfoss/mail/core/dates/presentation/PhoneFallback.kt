package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.PhoneCalendar

/**
 * The [phone]'s calendar app as a place for a date, for a login without a calendar. It is offered
 * while there was one when last asked; without a [phone] never. It is Compose state.
 */
class PhoneFallback(
    private val phone: PhoneCalendar?,
) {
    var offered: Boolean by mutableStateOf(false)
        private set

    /** Looks for the app again, which may have been installed or removed since. */
    fun ask() {
        offered = phone?.canOpen() == true
    }

    /** Opens the calendar app with [title] at [span]; false when it did not open. */
    fun open(
        title: String,
        span: DateSpan,
    ): Boolean = phone?.open(title, span) == true
}
