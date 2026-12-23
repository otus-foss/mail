package com.otusfoss.mail.feature.notifications.data

import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.mail.keywordPatch
import com.otusfoss.mail.core.mail.mailboxPatch
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.feature.notifications.domain.AlertedMail
import com.otusfoss.mail.feature.notifications.domain.MailAlerts
import kotlinx.serialization.json.JsonObject

/**
 * Clears the alerts of mail this device changed, once the server took [patches], by Email id, and
 * a patch itself says its mail was read or left the inbox, so nothing is asked of the server. A
 * change that still waits, or that the server refused, never comes here, so its alert stays. Reading
 * the mail of [staysRead] ends no alert.
 */
internal suspend fun MailAlerts.clearChanged(
    loginId: String,
    patches: Map<String, JsonObject>,
    mailboxes: Mailboxes,
    staysRead: Set<AlertedMail>,
) {
    val changed = showing().filter { it.loginId == loginId && it.emailId in patches }
    if (changed.isEmpty()) return
    val inboxes = mailboxes.keptInboxIds(loginId)
    val read = keywordPatch(Keywords.SEEN, on = true)
    val handled =
        changed.filter { alert ->
            val patch = patches.getValue(alert.emailId)
            (alert !in staysRead && patch.makes(read)) || inboxes.any { patch.makes(mailboxPatch(it, member = false)) }
        }
    if (handled.isNotEmpty()) clear(handled)
}

/** None while the device's copy cannot be read; the next check then finds a move on the server. */
private suspend fun Mailboxes.keptInboxIds(loginId: String): Set<String> =
    try {
        inboxIds(cached(loginId))
    } catch (expected: CacheStorageException) {
        emptySet()
    }

/** Whether this patch makes every change of [part]. */
private fun JsonObject.makes(part: JsonObject): Boolean = part.all { (path, value) -> get(path) == value }
