package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.SavedDate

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

/** The server's ids of these events; empty when one of them has none. */
internal fun List<SavedDate>.eventIds(): Set<String> =
    if (any { it.eventId == null }) emptySet() else mapNotNull { it.eventId }.toSet()
