package com.otusfoss.mail.core.dates.domain

import com.otusfoss.mail.core.messages.domain.threadSubject

/**
 * What an event is called until the user says otherwise: the booking's [title], else the mail's
 * [subject] without reply prefixes. Both are the sender's, so they are cut to one line of at most
 * [EVENT_TITLE_LIMIT] characters.
 */
fun eventTitle(
    title: String?,
    subject: String,
): String = titleWithinLimit((title?.takeUnless { it.isBlank() } ?: threadSubject(subject)).replace(SPACES, " ").trim())

/** [title] at most [EVENT_TITLE_LIMIT] characters long, without cutting a character in half. */
fun titleWithinLimit(title: String): String =
    if (title.length <= EVENT_TITLE_LIMIT) {
        title
    } else {
        title.take(EVENT_TITLE_LIMIT).dropLastWhile { it.isHighSurrogate() }
    }

const val EVENT_TITLE_LIMIT = 200

private val SPACES = Regex("""\s+""")
