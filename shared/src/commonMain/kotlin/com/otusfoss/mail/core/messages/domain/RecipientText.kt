package com.otusfoss.mail.core.messages.domain

/**
 * The people a field such as To holds, written as the user types or pastes them: addresses or
 * `Name <address>`, separated by commas, semicolons, or line breaks. Commas inside quotes or angle
 * brackets do not separate. A person also ends after a `>` and after a bare address, so a list
 * with only spaces between its addresses reads as several people.
 */
fun parseRecipients(text: String): List<MailSender> = splitRecipients(text).flatMap(::parseRecipient)

/** Whether [text] can be an address: one @ with something on both sides. */
fun isAddress(text: String): Boolean {
    val at = text.indexOf('@')
    return at > 0 && at < text.lastIndex && at == text.lastIndexOf('@')
}

/** The field text for these people, which [parseRecipients] reads back. */
fun List<MailSender>.recipientText(): String = joinToString(", ") { it.recipientText() }

/** One person as `Name <address>`, or the bare address when the name is blank or the same. */
fun MailSender.recipientText(): String {
    val shown = name.trim()
    return when {
        shown.isEmpty() || shown.equals(address, ignoreCase = true) -> address
        shown.any { it in NEEDS_QUOTES } -> "\"${shown.replace("\"", "")}\" <$address>"
        else -> "$shown <$address>"
    }
}

private fun parseRecipient(part: String): List<MailSender> {
    val open = part.lastIndexOf('<')
    val close = part.lastIndexOf('>')
    if (open < 0 || close < open) return barePeople(part)
    val address = part.substring(open + 1, close).trim()
    val before = part.substring(0, open)
    val nameStart = before.nameStart(address)
    val named = MailSender(before.substring(nameStart).unquoted(), address)
    return barePeople(before.substring(0, nameStart)) + listOf(named).filter { it.address.isNotEmpty() }
}

/**
 * Where the name of [address] starts in the text before its `<`: after the last other address. An
 * address inside quotes is part of the name, and [address] itself can be the name.
 */
private fun String.nameStart(address: String): Int =
    QUOTED_OR_ADDRESS
        .findAll(this)
        .lastOrNull { !it.value.startsWith('"') && !it.value.equals(address, ignoreCase = true) }
        ?.let { it.range.last + 1 }
        ?: 0

private fun barePeople(part: String): List<MailSender> =
    BARE_PERSON
        .findAll(part)
        .map { match ->
            val (name, address) = match.destructured
            if (address.isEmpty()) MailSender("", match.value.unquoted()) else MailSender(name.unquoted(), address)
        }.filter { it.address.isNotEmpty() }
        .toList()

private fun String.unquoted(): String = trim().trim('"').trim()

private fun splitRecipients(text: String): List<String> {
    val parts = mutableListOf<String>()
    var start = 0
    var quoted = false
    var bracketed = false

    fun finishPart(
        end: Int,
        next: Int,
    ) {
        parts += text.substring(start, end)
        start = next
    }

    fun closeBracket(index: Int) {
        bracketed = false
        finishPart(index + 1, next = index + 1)
    }
    text.forEachIndexed { index, char ->
        when {
            char == '"' -> quoted = !quoted
            char == '<' && !quoted -> bracketed = true
            char == '>' && bracketed -> closeBracket(index)
            char in SEPARATORS && !quoted && !bracketed -> finishPart(index, next = index + 1)
        }
    }
    parts += text.substring(start)
    return parts.map(String::trim).filter(String::isNotEmpty)
}

private const val SEPARATORS = ",;\n"

/** An address without brackets and any words before it, its name; or words without an address. */
private val BARE_PERSON = Regex("""(.*?)(\S*@\S*)|.+""")

/** Text in quotes, or an address outside them. */
private val QUOTED_OR_ADDRESS = Regex(""""[^"]*"|[^\s"@]+@[^\s"@]+""")
private const val NEEDS_QUOTES = ",;<>\"@"
