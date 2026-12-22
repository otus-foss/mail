package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

/**
 * A date that a mail's words take back from the older mail of its conversation: a visit that is off, a
 * bill that is paid, or a plan that ended. [day] is the one they name, null when they name none.
 */
@Serializable
data class Withdrawal(
    val kind: DateKind,
    val day: LocalDate? = null,
) {
    /** A date the user moved is still the one its mail stated. */
    fun covers(date: MailDate): Boolean = date.kind == kind && (day == null || day == (date.found ?: date.day))
}

/** What [subject] and [texts], the sender's own words, take back. */
internal fun withdrawals(
    subject: String,
    texts: List<String>,
): List<Withdrawal> = listOfNotNull(Withdrawal(DateKind.Event).takeIf { saysVisitOff(subject, texts) })
