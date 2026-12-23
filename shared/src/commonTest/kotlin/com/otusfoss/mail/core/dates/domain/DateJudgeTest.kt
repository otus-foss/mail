package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** The dates made of what a [WordJudge] says, with their times and quotes. */
class DateJudgeTest {
    private fun dates(
        text: String,
        subject: String = "",
    ): List<MailDate> {
        val mail = DateMail(subject, listOf(text), LocalDate.parse(ARRIVED))
        return WordJudge().datesIn(mail, passages(mail))
    }

    private fun quote(text: String): Pair<String, String> {
        val words = dates(text).single().source as DateSource.Words
        return words.text to words.text.substring(words.start, words.end)
    }

    @Test
    fun aDayBecomesADateOfTheKindTheJudgeSays() {
        assertEquals("Event 2027-01-29", read(dates("Our party 29 January 2027")))
        assertEquals("Due 2027-01-29", read(dates("Tell me by 29 January 2027")))
        assertEquals("", read(dates("We left on 29 January 2027")))
    }

    @Test
    fun anEventHasTheTimeBesideItsDay() {
        assertEquals("Event 2027-01-29 19:30", read(dates("Our party 29 January 2027 at 19:30")))
        assertEquals("Due 2027-01-29", read(dates("Tell me by 29 January 2027, 19:30")))
    }

    @Test
    fun ofSeveralDaysOfAKindTheSoonestCounts() =
        assertEquals(
            "Due 2027-01-25, Event 2027-02-03 18:00",
            read(dates("A party 5 February. A party 3 February at 18:00. Tell me by 25 January, or by 26 January.")),
        )

    @Test
    fun aDayWrittenTwiceTakesTheTimeFromWhereItIsTold() =
        assertEquals(
            "Event 2027-01-29 19:30",
            read(dates("Come at the usual hour: party 29 January at 19:30", subject = "Garden party 29 January")),
        )

    @Test
    fun theQuoteIsTheSentenceUpToTheDay() {
        assertEquals(
            "Come to our party 29 January" to "29 January",
            quote("Hi. Come to our party 29 January, all of you."),
        )
        assertEquals(
            "it over the last few weeks here it is at last, our party 29 January" to "29 January",
            quote(
                "Since so many of you asked me about it over the last few weeks here it is at last, our party 29 January",
            ),
        )
    }
}
