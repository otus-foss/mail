package com.otusfoss.mail.feature.outofoffice.data

import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapCapability
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.SetMethod
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.RulesBesideReply
import com.otusfoss.mail.core.mail.VacationResponseType
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.mayUse
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.feature.outofoffice.domain.AccountReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeReply
import com.otusfoss.mail.feature.outofoffice.domain.OutOfOfficeRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

/**
 * Each account's reply as its server's one `VacationResponse` (RFC 8621, section 8). Turning it on
 * goes through [rules], so the server keeps sorting mail while it replies.
 */
internal class JmapOutOfOfficeRepository(
    private val connections: JmapConnections,
    private val rules: RulesBesideReply,
    private val zone: () -> TimeZone = TimeZone::currentSystemDefault,
) : OutOfOfficeRepository {
    override suspend fun replies(): List<AccountReply> =
        coroutineScope {
            jmapCallOr(emptyList()) { connections.savedLogins() }
                .map { async { accountReply(it) } }
                .awaitAll()
                .filterNotNull()
        }

    /** Null for an account without automatic replies; one whose server does not answer may have them. */
    private suspend fun accountReply(login: JmapLogin): AccountReply? =
        jmapCallOr(AccountReply(login.id, login.name, reply = null)) {
            connections
                .mailAccount(login)
                .takeIf { it.mayUse(JmapCapability.VACATION_RESPONSE) }
                ?.let { AccountReply(login.id, login.name, read(it)) }
        }

    override suspend fun reply(accountId: String): OutOfOfficeReply? =
        connections.withMailAccount(accountId) { read(it) }

    private suspend fun read(account: MailAccount): OutOfOfficeReply =
        account.connection
            .call(GetMethod(VacationResponseType, account.id, properties = PROPERTIES))
            .list
            .firstOrNull()
            ?.toReply(zone())
            ?: OutOfOfficeReply()

    override suspend fun keepsRules(accountId: String): Boolean =
        connections.withMailAccount(accountId) { rules.canRun(it) } != false

    override suspend fun save(
        accountId: String,
        saved: OutOfOfficeReply,
        reply: OutOfOfficeReply,
    ): Boolean {
        val patch = reply.patch(saved, zone())
        return connections.withMailAccount(accountId) { account ->
            if (reply.enabled) {
                rules.keepRunning(account, turnOn = { write(account, patch) }, turnOff = { write(account, OFF) })
            } else {
                write(account, patch)
            }
        } == true
    }

    private suspend fun write(
        account: MailAccount,
        patch: JsonObject,
    ): Boolean =
        account.connection
            .call(SetMethod(VacationResponseType, account.id, update = mapOf(SINGLETON to patch)))
            .firstError == null

    private companion object {
        const val SINGLETON = "singleton"
        val PROPERTIES = listOf("isEnabled", "fromDate", "toDate", "textBody", "htmlBody")
        val OFF = JsonObject(mapOf("isEnabled" to JsonPrimitive(false)))
    }
}
