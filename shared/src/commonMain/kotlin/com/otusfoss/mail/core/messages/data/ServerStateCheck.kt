package com.otusfoss.mail.core.messages.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.GetResult
import com.otusfoss.core.jmap.JmapCall
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailboxObject
import com.otusfoss.mail.core.mail.MailboxType
import com.otusfoss.mail.core.mail.mailAccount
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/**
 * Tells whether mail changed on the server without push, for servers or devices where push does
 * not arrive. Each check reads every saved login's `Email` and `Mailbox` states with `/get` calls
 * for no ids (RFC 8620, section 5.1), one small request per login. Call [changed] from one
 * coroutine at a time.
 */
internal class ServerStateCheck(
    private val connections: JmapConnections,
) {
    private var last: Map<String, List<String>> = emptyMap()

    /**
     * True when some login's states differ from the last check. A login's first check only records
     * its states, and a login whose read fails keeps its last ones and counts as unchanged.
     */
    suspend fun changed(): Boolean {
        val logins = jmapCallOr(emptyList()) { connections.savedLogins() }
        val read =
            coroutineScope { logins.map { login -> async { states(login)?.let { login.id to it } } }.awaitAll() }
                .filterNotNull()
                .toMap()
        val changed = read.any { (id, states) -> last[id]?.let { it != states } == true }
        last = last.filterKeys { id -> logins.any { it.id == id } } + read
        return changed
    }

    private suspend fun states(login: JmapLogin): List<String>? =
        jmapCallOr(null) {
            val account = connections.mailAccount(login)
            lateinit var emails: JmapCall<GetResult<EmailObject>>
            lateinit var folders: JmapCall<GetResult<MailboxObject>>
            val response =
                account.connection.send {
                    emails = call(GetMethod(EmailType, account.id, NO_IDS))
                    folders = call(GetMethod(MailboxType, account.id, NO_IDS))
                }
            listOf(response[emails].state, response[folders].state)
        }

    private companion object {
        val NO_IDS = JmapIds.Of(emptyList())
    }
}
