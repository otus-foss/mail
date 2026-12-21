package com.otusfoss.mail.feature.folders.data

import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.testing.adaConnections

/**
 * Ada's folders at a server that offers [session] and answers with [reply], recording in [sent]
 * each request it answered.
 */
internal fun folderRepository(
    session: String,
    sent: MutableList<String>,
    reply: (String) -> String,
): JmapFolderRepository {
    val connections =
        adaConnections(session) { body ->
            val answer = reply(body)
            sent += body
            answer
        }
    return JmapFolderRepository(connections, Mailboxes(InMemoryMailCache()))
}
