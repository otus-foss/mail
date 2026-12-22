package com.otusfoss.mail.core.dates.presentation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.otusfoss.mail.core.dates.domain.DateSpan
import com.otusfoss.mail.core.dates.domain.PhoneCalendar

/**
 * The [phone]'s calendar app as a place for a date, for a login without a calendar. It is offered
 * while there was one when last asked and until it did not open; without a [phone] never. It is
 * Compose state.
 */
class PhoneFallback(
    private val phone: PhoneCalendar?,
) {
    private var installed by mutableStateOf(false)
    private var refused by mutableStateOf(false)

    val offered: Boolean get() = installed && !refused

    /** Looks for the app again, which may have been installed or removed since. */
    fun ask() {
        installed = phone?.canOpen() == true
    }

    /** Opens the calendar app with [title] at [span]. */
    fun open(
        title: String,
        span: DateSpan,
    ) {
        if (phone?.open(title, span) == false) refused = true
    }
}
