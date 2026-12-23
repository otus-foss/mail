package com.otusfoss.mail.core.messages.domain

import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** How long a sent mail waits for a reply before it comes back, as chosen while writing it. */
@Serializable
sealed interface ReplyWait {
    /** Until 8:00, [days] days after the mail goes out, whenever that is. */
    @Serializable
    @SerialName("days")
    data class Days(
        val days: Int,
    ) : ReplyWait

    /** Until [at], a local date and time the user picked. */
    @Serializable
    @SerialName("until")
    data class Until(
        val at: LocalDateTime,
    ) : ReplyWait
}

/** The ready-made waits, shortest first. */
val REPLY_WAITS = listOf(ReplyWait.Days(days = 3), ReplyWait.Days(days = 7), ReplyWait.Days(days = 14))

/**
 * This wait for a mail that goes out at [sentAt]. A picked time the mail goes out after, as when
 * its send was scheduled later, becomes the shortest ready-made wait.
 */
fun ReplyWait.after(sentAt: LocalDateTime): ReplyWait =
    if (this is ReplyWait.Until && at <= sentAt) REPLY_WAITS.first() else this

/** When a mail that goes out at [sentAt] comes back after this wait. */
fun ReplyWait.remindAt(sentAt: LocalDateTime): LocalDateTime =
    when (val wait = after(sentAt)) {
        is ReplyWait.Days -> sentAt.date.plus(DatePeriod(days = wait.days)).atTime(MORNING)
        is ReplyWait.Until -> wait.at
    }
