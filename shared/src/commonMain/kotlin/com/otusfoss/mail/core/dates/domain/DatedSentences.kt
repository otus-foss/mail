package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.text.wordsBefore

/** A sentence and the days written in it, read as the finder reads them. */
internal class Said(
    val words: String,
    val days: List<NamedDay>,
) {
    /** What tells it from the others: "this session is cancelled" may stand twice, about two days. */
    val wordsAndDays: Pair<String, List<WrittenDate>> get() = words to days.map { it.date }
}

/** A day in a sentence, with the words that [lead] to it and the [clause] between commas around it. */
internal class NamedDay(
    val date: WrittenDate,
    val lead: String,
    val clause: String,
)

internal fun datedSentences(text: String): List<Said> = dateLines(text).said()

internal fun List<DateLine>.said(): List<Said> =
    flatMap { line ->
        val days = line.dates.groupBy { line.sentenceText(it.range).trim() }
        line.sentences().map { sentence -> Said(sentence, days[sentence].orEmpty().map(line::named)) }
    }

private fun DateLine.named(date: WrittenDate): NamedDay {
    val around = sentence(date.range)
    val before = folded.substring(around.first, date.range.first)
    val after = folded.substring(date.range.last + 1, maxOf(date.range.last + 1, around.last + 1))
    val opening = before.split(CLAUSE_END).last()
    val clause = opening + folded.substring(date.range) + after.split(CLAUSE_END).first()
    return NamedDay(date, before.wordsBefore(before.length, LEAD), clause)
}

private const val LEAD = 30
private val CLAUSE_END = Regex("""[,;] | (?:but|aber|mais|ma) """)
