package com.otusfoss.mail.app

import com.otusfoss.mail.core.dates.presentation.MailDates
import com.otusfoss.mail.core.dates.presentation.moveKept
import com.otusfoss.mail.core.dates.presentation.moveRefused
import com.otusfoss.mail.core.dates.presentation.waitForMoves
import com.otusfoss.mail.core.mail.movesMail
import com.otusfoss.mail.core.messages.data.EmailChangeQueue
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

/**
 * The marks and moves that wait for the server. A change it took ends the mail's alerts. The dates that
 * a move to Trash or Spam took with it stay off once the server took it, and come back once it refused.
 * A refused move nobody was told of waits in [MailDeviceStores.refusedMoves] for Mail to say so.
 */
internal fun MailServices.changeQueue(): EmailChangeQueue =
    EmailChangeQueue(
        connections,
        cache,
        stores.waiting.changes,
        host.wakeOutbox,
        io = io,
        sent = { loginId, patches ->
            endAlerts(loginId, patches)
            dates.afterMoves(loginId, patches, MailDates::moveKept)
        },
        refused = { loginId, patches -> dates.afterMoves(loginId, patches, MailDates::moveRefused) },
        moveRefused = { loginId, messages -> withContext(io) { stores.refusedMoves.add(loginId, messages) } },
    )

/** Runs [change] on the main thread with the emails that [patches] move, when dates went with one of them. */
private suspend fun DateServices.afterMoves(
    loginId: String,
    patches: Map<String, JsonObject>,
    change: MailDates.(loginId: String, emailIds: Set<String>) -> Unit,
) {
    val moved = patches.filterValues { it.movesMail }.keys
    if (kept.waitForMoves(loginId, moved)) withContext(main) { kept.change(loginId, moved) }
}
