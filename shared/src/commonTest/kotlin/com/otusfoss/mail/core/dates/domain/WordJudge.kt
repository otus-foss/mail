package com.otusfoss.mail.core.dates.domain

/**
 * A judge that takes each day for what the word right before it says: "party" is an event, "by" a
 * deadline, and any other word nothing. It notes the texts it was [asked] about.
 */
internal class WordJudge(
    override val version: Int = 1,
) : DateJudge {
    val asked = mutableListOf<String>()

    override fun judge(text: String): List<Judgement?> {
        asked += text
        return text.split(DAY_AHEAD).dropLast(1).map { before ->
            when (before.trim().substringAfterLast(' ')) {
                "party" -> Judgement(DateKind.Event, 0.9f)
                "by" -> Judgement(DateKind.Due, 0.9f)
                else -> null
            }
        }
    }
}
