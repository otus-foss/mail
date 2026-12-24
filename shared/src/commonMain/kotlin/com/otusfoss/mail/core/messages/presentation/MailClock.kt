package com.otusfoss.mail.core.messages.presentation

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * The time as the screens read it. It stands still until [read], which the app calls at each full
 * minute while Mail is on screen and again when Mail comes back, so a screen that stays open shows
 * the day it is. [time] and [zone] are the device's, or a test's own.
 */
class MailClock(
    private val time: () -> Instant = { Clock.System.now() },
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    /** The moment last read. */
    var now: Instant by mutableStateOf(time())
        private set

    /** The device's zone as last read, for times that are written as the clock shows them. */
    var deviceZone: TimeZone by mutableStateOf(zone())
        private set

    /** The day in the device's zone, as state that changes only when the day does. */
    val today: LocalDate by derivedStateOf { now.toLocalDateTime(deviceZone).date }

    /** Whether [moment] has passed. A screen asks `mailHasPassed`, which recomposes only when the answer changes. */
    fun hasPassed(moment: Instant): Boolean = now >= moment

    /** Reads the device's time and zone again, which covers a phone that slept and a changed clock or zone. */
    fun read() {
        now = time()
        deviceZone = zone()
    }

    /** How long until the next full minute, so reading then does not drift. */
    fun untilNextMinute(): Duration =
        1.minutes - time().toEpochMilliseconds().mod(1.minutes.inWholeMilliseconds).milliseconds
}
