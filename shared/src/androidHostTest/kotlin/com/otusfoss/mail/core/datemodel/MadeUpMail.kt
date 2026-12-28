package com.otusfoss.mail.core.datemodel

import com.otusfoss.mail.core.dates.data.dateMail
import com.otusfoss.mail.core.mail.EmailObject
import kotlinx.datetime.TimeZone
import java.io.File

/**
 * A mail from a file of made-up ones, with the dates it should give in [want], as
 * ../ml/models/date-detection/README.md describes such a file.
 */
internal class MadeUpMail(
    val id: String,
    val kind: String,
    val want: String,
    val zone: TimeZone,
    val email: EmailObject,
)

internal fun madeUpMails(file: File): List<MadeUpMail> =
    file
        .readText()
        .split(OPENS)
        .filter { it.isNotBlank() }
        .map { madeUpMail(it.trimEnd('\n').lines()) }

private fun madeUpMail(lines: List<String>): MadeUpMail {
    val (id, kind, want) = lines.first().split("|").map { it.trim() }
    val fields = lines.drop(1).takeWhile { FIELD.matches(it) }
    val field = fields.associate { it.first() to it.drop(2).trim() }
    val (plain, html) = bodies(lines.drop(1 + fields.size).joinToString("\n"))
    val received = field['R'] ?: "2027-01-12"
    val email = dateMail(plain, html, field['S'].orEmpty(), if ('T' in received) received else "${received}T09:00:00Z")
    val list = "list" in field['F'].orEmpty()
    return MadeUpMail(
        id,
        kind,
        want,
        TimeZone.of(field['Z'] ?: "Europe/Zurich"),
        if (list) {
            email.copy(
                listUnsubscribe = listOf("https://example.org/u"),
                listId = "<news.example.org>",
            )
        } else {
            email
        },
    )
}

/** The text and the HTML of a body, of which it may have one or both. */
private fun bodies(body: String): Pair<String?, String?> {
    val html = body.substringAfter(HTML_FOLLOWS, body.takeIf { it.startsWith("<") }.orEmpty())
    val plain = body.substringBefore(HTML_FOLLOWS).takeUnless { it.startsWith("<") }
    return plain to html.ifEmpty { null }
}

private const val HTML_FOLLOWS = "\n~~~html\n"
private val OPENS = Regex("(?m)^=== ")
private val FIELD = Regex("[SRFZ]:.*")
