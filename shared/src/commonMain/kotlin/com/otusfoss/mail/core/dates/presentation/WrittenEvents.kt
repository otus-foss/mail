package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DatedMail
import com.otusfoss.mail.core.dates.domain.SavedDate
import com.otusfoss.mail.core.dates.domain.isNamedWith

/**
 * Whether this device added the event of a file's [uid], from any mail of the login and [sender].
 * Everyone who got the file knows its uid, so another sender's mail may not write over that event.
 */
internal fun MailDates.added(
    loginId: String,
    sender: String?,
    uid: String?,
): Boolean = written(loginId, sender, uid).isNotEmpty()

/** The events this device added from mail of the login and [sender]. */
internal fun MailDates.written(
    loginId: String,
    sender: String?,
): List<SavedDate> =
    decisions
        .filterKeys { it.loginId == loginId && shown.records[it]?.sender == sender }
        .values
        .flatMap { it.events }
        .filter { it.written }

/** Those of them under a file's [uid]. */
internal fun MailDates.written(
    loginId: String,
    sender: String?,
    uid: String?,
): List<SavedDate> = if (uid == null) emptyList() else written(loginId, sender).filter { it.uid == uid }

/**
 * The uid this device added the booking of [dated] under, at the same time, from another mail of
 * [sender]. That mail's file may have had a uid of its own.
 */
internal fun MailDates.bookedUid(
    dated: DatedMail,
    sender: String?,
): String? {
    val (mail, date) = dated
    if (date.booking == null || sender == null) return null
    return written(mail.loginId, sender)
        .firstOrNull { it.date.booking == date.booking && it.date.isNamedWith(date) }
        ?.uid
}

/** The server's ids of these events; empty when one of them has none. */
internal fun List<SavedDate>.eventIds(): Set<String> =
    if (any { it.eventId == null }) emptySet() else mapNotNull { it.eventId }.toSet()
