package com.otusfoss.mail.core.text

/**
 * These lines with a paragraph that a mail app wrapped at a fixed width back on one line: a long
 * line that ends inside a sentence takes the next one when that starts in lowercase, or when [goesOn]
 * says so. A paragraph stops growing at [MAX_PARAGRAPH] characters.
 */
internal fun List<String>.unwrapped(goesOn: (line: String, next: String) -> Boolean = { _, _ -> false }): List<String> =
    buildList {
        var wrapped = false
        this@unwrapped.forEach { line ->
            val joins =
                isNotEmpty() &&
                    last().length + line.length < MAX_PARAGRAPH &&
                    ((wrapped && line.first().isLowerCase()) || goesOn(last(), line))
            if (joins) this[lastIndex] = "${last()} $line" else add(line)
            wrapped = line.length >= WRAP_WIDTH && line.last() !in ENDINGS
        }
    }

private const val WRAP_WIDTH = 55
private const val MAX_PARAGRAPH = 1_000
private const val ENDINGS = ".!?:"
