package com.otusfoss.mail.core.messages.presentation.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.otusfoss.core.dateformat.currentLocalDate
import com.otusfoss.mail.core.messages.presentation.MailClock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * The day mail lists count their dates from, or null for the current date. Screenshot tests pin
 * it so rows read the same any day.
 */
val LocalToday: ProvidableCompositionLocal<LocalDate?> = compositionLocalOf { null }

/** The time the screens follow, which the app provides, or null where the device's clock is read once. */
val LocalMailClock: ProvidableCompositionLocal<MailClock?> = compositionLocalOf { null }

/** The pinned [LocalToday], else the day of [LocalMailClock], else the device's date. */
@Composable
fun mailToday(): LocalDate = LocalToday.current ?: LocalMailClock.current?.today ?: currentLocalDate()

/** The zone times show in: the one [LocalMailClock] last read, else the device's. */
@Composable
fun mailZone(): TimeZone = LocalMailClock.current?.deviceZone ?: TimeZone.currentSystemDefault()

/** Whether [moment] has passed, by [LocalMailClock] or else the device. Recomposes only when the answer changes. */
@Composable
fun mailHasPassed(moment: Instant): Boolean {
    val clock = LocalMailClock.current ?: return Clock.System.now() >= moment
    val passed by remember(clock, moment) { derivedStateOf { clock.hasPassed(moment) } }
    return passed
}
