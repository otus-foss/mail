package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

private class Quoted(
    val rule: String,
    val text: String,
    val quote: String,
    val date: String,
    val subject: String = "",
)

private fun quoted(vararg cases: Quoted) {
    val wrong =
        cases.mapNotNull { case ->
            val mail = DateMail(case.subject, listOf(case.text), LocalDate.parse(ARRIVED))
            val words = findWrittenDates(mail).singleOrNull()?.source as? DateSource.Words
            val found = words?.let { it.text to it.text.substring(it.start, it.end) }
            "${case.rule}: read $found".takeIf { found != case.quote to case.date }
        }
    assertEquals("", wrong.joinToString("\n"))
}

private const val LONG = "We would like to remind you that the yearly contribution for your garden plot number twelve"

class DateQuoteTest {
    @Test
    fun theExampleOfTheModel() {
        val mail = DateMail("", listOf("Zahlbar bis 29. Januar 2027"), LocalDate.parse(ARRIVED))
        val source = findWrittenDates(mail).single().source
        assertEquals(DateSource.Words("Zahlbar bis 29. Januar 2027", 12, 27), source)
    }

    @Test
    fun beforeTheDate() =
        quoted(
            Quoted("the sentence", "Hi. Your bill is due on 29 Jan.", "Your bill is due on 29 Jan", "29 Jan"),
            Quoted("up to the date", "Pay by 29 January, thank you.", "Pay by 29 January", "29 January"),
            Quoted("the weekday", "Due: Friday, 29 January", "Due: Friday, 29 January", "Friday, 29 January"),
            Quoted(
                "a long sentence starts at the phrase",
                "$LONG is due on 29 January.",
                "is due on 29 January",
                "29 January",
            ),
            Quoted("over its label", "Due date\n29.01.2027", "Due date 29.01.2027", "29.01.2027"),
            Quoted(
                "an event's time",
                "Your appointment on 29 January at 14:30 Uhr, room 3.",
                "Your appointment on 29 January at 14:30 Uhr",
                "29 January at 14:30 Uhr",
            ),
            Quoted("links left out", "See https://example.org/a now. Due 29.01.2027", "Due 29.01.2027", "29.01.2027"),
        )

    @Test
    fun afterTheDate() =
        quoted(
            Quoted("to the phrase", "29.01.2027 is due for rent.", "29.01.2027 is due", "29.01.2027"),
            Quoted(
                "the sentence's start",
                "Der Betrag ist am 29.01.2027 fällig, danke.",
                "Der Betrag ist am 29.01.2027 fällig",
                "29.01.2027",
            ),
            Quoted(
                "a long sentence starts at the date",
                "$LONG must reach us, 29 January is the deadline.",
                "29 January is the deadline",
                "29 January",
            ),
        )

    @Test
    fun theBodyIsQuotedBeforeTheSubject() =
        quoted(
            Quoted("body", "Please pay by 29 January.", "Please pay by 29 January", "29 January", "Due 29 January"),
            Quoted("subject only", "See the attachment.", "Due 29 January", "29 January", "Due 29 January"),
        )
}
