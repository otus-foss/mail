package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.assertEquals

/**
 * A body [text] and what the finder reads in it, such as "Due 2027-01-29" or
 * "Event 2027-01-29 14:30 60m"; several dates are joined by ", ", and "" is nothing.
 */
internal class DateCase(
    val rule: String,
    val text: String,
    val expected: String = "",
    val subject: String = "",
    val arrived: String = ARRIVED,
    val fromList: Boolean = false,
)

/** A Wednesday. */
internal const val ARRIVED = "2027-01-20"

/** A Tuesday, the day the mails of the outside checks arrive. */
internal const val TUESDAY = "2027-01-12"

/** A mail that arrived on [TUESDAY]. */
internal fun tuesday(
    rule: String,
    text: String,
    expected: String = "",
    subject: String = "",
    fromList: Boolean = false,
): DateCase = DateCase(rule, text, expected, subject, TUESDAY, fromList)

/** A whole short mail, named by its [subject] when it reads wrongly. */
internal fun mail(
    subject: String,
    body: String,
    expected: String = "",
    fromList: Boolean = false,
): DateCase = DateCase(rule = subject, text = body, expected = expected, subject = subject, fromList = fromList)

/** Reports every case that reads wrongly at once. */
internal fun check(vararg cases: DateCase) {
    val wrong =
        cases.mapNotNull { case ->
            val mail = DateMail(case.subject, listOf(case.text), LocalDate.parse(case.arrived), case.fromList)
            val found = read(findWrittenDates(mail))
            "${case.rule}: expected '${case.expected}', read '$found'".takeIf { found != case.expected }
        }
    assertEquals("", wrong.joinToString("\n"))
}

internal fun read(dates: List<MailDate>): String =
    dates.joinToString { date ->
        listOfNotNull(date.kind.name, "${date.day}", date.time?.toString(), date.minutes?.let { "${it}m" })
            .joinToString(" ")
    }
