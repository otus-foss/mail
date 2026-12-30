package com.otusfoss.mail.feature.outofoffice.presentation

import com.otusfoss.core.dateformat.DateFormatter
import com.otusfoss.core.dateformat.formatNamedDay
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import kotlinx.datetime.LocalDate

/** The page's and its settings row's title. */
const val OUT_OF_OFFICE = "Out of office"

/** Who is away and until when, for the settings row; an only account goes without its name. */
fun OutOfOfficeState.summary(
    dates: DateFormatter,
    today: LocalDate,
): String {
    val away = accounts.filter { it.reply.isOn(today) }
    return when {
        away.isEmpty() -> OFF
        accounts.size == 1 -> away.single().reply.summary(dates, today)
        else -> away.joinToString(", ") { it.summary(dates, today) }
    }
}

/** What each account in [away] says in the inbox while its replies go out: its name shows only among several. */
internal fun List<ReplyAccount>.stripTexts(
    dates: DateFormatter,
    today: LocalDate,
): List<Pair<ReplyAccount, String>> =
    map { account ->
        val lastDay = account.reply.lastDay
        account to
            when {
                size > 1 -> account.summary(dates, today)
                lastDay == null -> OUT_OF_OFFICE
                else -> "$OUT_OF_OFFICE until ${dates.formatNamedDay(lastDay)}"
            }
    }

/** One account's state, such as "Until Nov 13", "From Oct 30", or "Off". */
internal fun OutOfOfficeReply.summary(
    dates: DateFormatter,
    today: LocalDate,
): String =
    when {
        !isOn(today) -> OFF
        firstDay != null && startsAfter(today) -> "From ${dates.formatNamedDay(firstDay)}"
        lastDay != null -> "Until ${dates.formatNamedDay(lastDay)}"
        else -> UNTIL_TURNED_OFF
    }

/** The days the reply covers, such as "Oct 30 to Nov 13". */
internal fun OutOfOfficeReply.days(dates: DateFormatter): String =
    when {
        firstDay != null && lastDay != null && firstDay != lastDay -> {
            "${dates.formatNamedDay(firstDay)} to ${dates.formatNamedDay(lastDay)}"
        }

        firstDay != null && lastDay != null -> {
            dates.formatNamedDay(firstDay)
        }

        firstDay != null -> {
            "From ${dates.formatNamedDay(firstDay)}"
        }

        lastDay != null -> {
            "Until ${dates.formatNamedDay(lastDay)}"
        }

        else -> {
            UNTIL_TURNED_OFF
        }
    }

/** "Company A until Nov 13". */
private fun ReplyAccount.summary(
    dates: DateFormatter,
    today: LocalDate,
): String = "$name ${reply.summary(dates, today).replaceFirstChar(Char::lowercase)}"

private const val OFF = "Off"
private const val UNTIL_TURNED_OFF = "Until I turn it off"
