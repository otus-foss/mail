package com.otusfoss.mail.live

import com.otusfoss.core.accounts.domain.ConnectOutcome
import com.otusfoss.core.accounts.domain.JmapAccountDraft
import com.otusfoss.mail.app.MailServices
import com.otusfoss.mail.core.mail.Keywords
import com.otusfoss.mail.core.messages.domain.Draft
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.MailSender
import com.otusfoss.mail.core.messages.domain.SendTime
import com.otusfoss.mail.core.messages.domain.SentMessage
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Mail itself, signed in to one account as a user would, with nothing kept from before. */
internal class LiveMail private constructor(
    val server: LiveServer,
    val username: String,
    val services: MailServices,
    val loginId: String,
) {
    val address: String = server.address(username)

    suspend fun list(
        folderId: String,
        query: MailQuery = MailQuery(),
    ): InboxSnapshot = services.mail.messages(MailScope.Folder(loginId, folderId), query).orFail()

    /** The row of [folderId] with [subject]. */
    suspend fun row(
        folderId: String,
        subject: String,
    ): MailMessage {
        val rows = list(folderId).messages
        return requireNotNull(rows.firstOrNull { it.subject == subject }) {
            "No row \"$subject\" among ${rows.map { it.subject }}"
        }
    }

    fun draft(
        to: String,
        subject: String,
        body: String = "Written in Mail.",
    ): Draft =
        Draft(
            accountId = loginId,
            from = MailSender("", address, loginId),
            to = listOf(MailSender("", to)),
            subject = subject,
            body = body,
        )

    suspend fun send(
        draft: Draft,
        time: SendTime = SendTime.Now,
    ): SentMessage = services.sender.send(draft, answered = null, time).getOrThrow()

    /** The keywords of [emailId], without the attachment ones Stalwart adds on its own. */
    suspend fun keywords(
        other: OtherClient,
        emailId: String,
    ): Set<String> =
        requireNotNull(other.email(emailId)) { "No email $emailId" }.names("keywords") - ATTACHMENT_KEYWORDS

    companion object {
        suspend fun signedIn(
            server: LiveServer,
            username: String = server.user,
            engine: HttpClientEngine? = null,
        ): LiveMail {
            val services = MailServices(createClient = { liveClient(engine) })
            val outcome = services.accounts.connect(JmapAccountDraft(server.url, username, server.password))
            val account = (outcome as? ConnectOutcome.Connected)?.account ?: error("Sign-in failed: $outcome")
            return LiveMail(server, username, services, account.id)
        }
    }
}

/** A list that loaded, or a failure that names why an account did not. */
private fun InboxSnapshot.orFail(): InboxSnapshot {
    check(unavailable.isEmpty()) { "Mail could not load: ${unavailable.map { it.reason }}" }
    return this
}

internal val Set<String>.seen: Boolean get() = Keywords.SEEN in this

private val ATTACHMENT_KEYWORDS = setOf("\$hasattachment", "\$hasnoattachment")

/** Runs [test] against the named server, in real time. */
internal fun live(
    within: Duration = 3.minutes,
    test: suspend CoroutineScope.(LiveServer) -> Unit,
) {
    val server = LiveServer.named()
    runBlocking { withTimeout(within) { test(server) } }
}

/** [read]'s first answer that is not null, or null once [within] passed; for delivery and other server work. */
internal suspend fun <T : Any> eventually(
    within: Duration = 30.seconds,
    read: suspend () -> T?,
): T? =
    withTimeoutOrNull(within) {
        var found = read()
        while (found == null) {
            delay(500.milliseconds)
            found = read()
        }
        found
    }
