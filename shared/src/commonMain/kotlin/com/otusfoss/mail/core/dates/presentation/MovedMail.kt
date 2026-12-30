package com.otusfoss.mail.core.dates.presentation

import com.otusfoss.mail.core.dates.domain.DateDecision
import com.otusfoss.mail.core.dates.domain.TakenOff
import com.otusfoss.mail.core.dates.domain.givenBack
import com.otusfoss.mail.core.remoteimages.domain.MessageKey

/** The server moved [ids] of this login, so the dates that went with them stay off. */
internal fun MailDates.moveKept(
    loginId: String,
    ids: Set<String>,
) {
    val now = current
    write(
        now.takenWith(loginId, ids).mapValues { (mail, taken) ->
            val open = taken.with - ids
            now.getValue(mail).copy(takenOff = taken.copy(with = open).takeIf { open.isNotEmpty() })
        },
    )
}

/** The server refused to move [ids] of this login, so the dates that went with them are back. */
internal fun MailDates.moveRefused(
    loginId: String,
    ids: Set<String>,
) = giveBack(current.takenWith(loginId, ids))

/** Whether dates went with any of [ids], which a move that the server answered then settles. */
internal fun MailDates.waitForMoves(
    loginId: String,
    ids: Set<String>,
): Boolean = decisions.takenWith(loginId, ids).isNotEmpty()

/** Puts the dates [taken] off these mails back, in one step. */
internal fun MailDates.giveBack(taken: Map<MessageKey, TakenOff>) {
    val now = current
    write(taken.mapValues { (mail, before) -> now[mail]?.givenBack(before) }.withoutNulls())
}

/** What went with any of [ids], by the mail it was taken off. */
private fun Map<MessageKey, DateDecision>.takenWith(
    loginId: String,
    ids: Set<String>,
): Map<MessageKey, TakenOff> =
    filterKeys { it.loginId == loginId }
        .mapNotNull { (mail, decision) -> decision.takenOff?.let { mail to it } }
        .filter { (_, taken) -> taken.with.any(ids::contains) }
        .toMap()
