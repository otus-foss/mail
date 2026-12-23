package com.otusfoss.mail.core.dates.domain

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** What a judge reads of a mail: "@" stands here for a day ahead, "#" for any other day. */
class MarkedMailTest {
    private fun read(
        text: String,
        subject: String = "",
    ): List<Passage> = passages(DateMail(subject, listOf(text), LocalDate.parse(ARRIVED)))

    private fun Passage.shown() = text.trim().replace(DAY_AHEAD, '@').replace(OTHER_DAY, '#')

    private fun assertRead(
        expected: String,
        text: String,
        vararg days: String,
    ) {
        val passage = read(text).singleOrNull()
        assertEquals(expected, passage?.shown(), text)
        assertEquals(days.toList(), passage?.days.orEmpty().map { "${it.day}" }, text)
    }

    @Test
    fun eachWrittenDayIsOneMark() {
        assertRead("The choir sings on @ in Bern", "The choir sings on 29 January 2027 in Bern", "2027-01-29")
        assertRead("Wir essen am @ bei uns", "Wir essen am Freitag, 29. Januar bei uns", "2027-01-29")
        assertRead("Not # but @", "Not 5 January 2027 but 5 February 2027", "2027-02-05")
    }

    /** Of 9 February and 2 September only the first is within half a year, which settles nothing. */
    @Test
    fun aDayThatCanBeReadTwoWaysIsNotJudged() {
        assertEquals(emptyList(), read("Shall we meet on 02/09?"))
        assertRead("Shall we meet on @?", "Shall we meet on Tuesday 02/09?", "2027-02-09")
    }

    @Test
    fun aStretchOfDaysHasAMarkForItsStart() =
        assertRead(
            "Siamo via dal @ al @",
            "Siamo via dal 17 al 24 febbraio",
            "2027-02-17",
            "2027-02-24",
        )

    @Test
    fun aMailWithNoDayAheadHasNoPassage() {
        assertEquals(emptyList(), read("See you soon"))
        assertEquals(emptyList(), read("It was lovely on 5 January 2027"))
        assertEquals(emptyList(), read(""))
    }

    @Test
    fun aMailWithMoreDaysThanAPersonWritesHasNone() {
        val days = (1..13).joinToString("\n") { "Lesson on $it March 2027" }

        assertEquals(emptyList(), read(days))
        assertEquals(12, read(days.substringBeforeLast('\n')).sumOf { it.days.size })
    }

    @Test
    fun aMailWithDaysAllOverItIsAProgrammeAndHasNone() {
        val filler = "We walked along the lake and talked about the garden. ".repeat(12)
        val days = (1..5).map { "Lesson on $it March 2027. $filler" }

        assertEquals(emptyList(), read(days.joinToString("\n")))
        assertEquals(4, read(days.dropLast(1).joinToString("\n")).size)
    }

    @Test
    fun marksTheMailHoldsItselfAreNoDays() = assertRead("A   B @", "A \uE000 B 29 January 2027", "2027-01-29")

    @Test
    fun theSubjectComesFirst() {
        val passage = read("Bring a cake.", subject = "Party on 29 January").single()

        assertEquals("Party on @\nBring a cake.", passage.shown())
        assertEquals(DAY_AHEAD, passage.text[passage.days.single().place])
    }

    @Test
    fun aLongMailIsReadAroundItsDaysWithItsSubject() {
        val filler = "We walked along the lake and talked about the garden. ".repeat(60)
        val text = "First 29 January. $filler Then 5 February, or 6 February. $filler"

        val passages = read(text, subject = "News from us")

        assertEquals(listOf(1, 2), passages.map { it.days.size })
        passages.forEach { passage ->
            assertTrue(passage.text.length <= 1200, "${passage.text.length} letters")
            assertTrue(passage.text.startsWith("News from us\n"))
            passage.days.forEach { assertEquals(DAY_AHEAD, passage.text[it.place]) }
        }
    }
}
