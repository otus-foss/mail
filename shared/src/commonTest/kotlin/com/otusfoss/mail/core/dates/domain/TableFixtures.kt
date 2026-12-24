package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.data.htmlToText

/** A greeting over an HTML table as the finder reads it, its first row the headings; cells are split by "|". */
internal fun table(vararg rows: String): String =
    rows
        .joinToString("", "<p>Hello,</p><table>", "</table>") { row ->
            row.split('|').joinToString("", "<tr>", "</tr>") { "<td>$it</td>" }
        }.htmlToText(markCells = true)
