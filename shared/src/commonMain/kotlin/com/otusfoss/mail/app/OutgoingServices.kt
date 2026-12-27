package com.otusfoss.mail.app

import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.messages.domain.ScheduledSends
import com.otusfoss.mail.core.reminders.domain.Reminders
import com.otusfoss.mail.feature.compose.data.JmapComposeMail
import com.otusfoss.mail.feature.compose.domain.MailOutbox
import com.otusfoss.mail.feature.compose.domain.RemindedSends
import kotlin.coroutines.CoroutineContext

/**
 * What sends mail after Write closed, through [compose]: the [outbox] and the [scheduled] sends.
 * [reminders] keep when a sent mail comes back without a reply.
 */
internal class OutgoingServices(
    compose: JmapComposeMail,
    stores: MailDeviceStores,
    host: MailPlatform,
    reminders: Reminders,
    io: CoroutineContext,
    connections: JmapConnections,
) {
    /** Messages handed over for sending, kept until the server has them; see docs/compose.md. */
    val outbox =
        MailOutbox(
            stores.waiting.outbox,
            compose.server,
            host.wakeOutbox,
            io = io,
            drafts = compose.drafts.outbox,
            reminders = reminders,
            removed = { connections.hasNoLogin(it) },
        )
    val scheduled: ScheduledSends = RemindedSends(compose.sender, outbox.reminders)
}

/** Whether the login [accountId] is known to be gone; a list that cannot be read says nothing. */
private suspend fun JmapConnections.hasNoLogin(accountId: String): Boolean =
    try {
        savedLogins().none { it.id == accountId }
    } catch (_: LoginStoreException) {
        false
    }
