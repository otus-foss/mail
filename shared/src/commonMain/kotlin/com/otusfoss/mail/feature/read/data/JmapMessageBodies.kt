package com.otusfoss.mail.feature.read.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.jmapDecoding
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.messages.data.BODY_ARGUMENTS
import com.otusfoss.mail.core.messages.data.BODY_PROPERTIES
import com.otusfoss.mail.core.messages.data.receivedAt
import com.otusfoss.mail.core.messages.data.receivedMillis
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MessageBodies
import com.otusfoss.mail.core.messages.domain.MessageContent
import com.otusfoss.mail.core.messages.domain.isDeviceDraftId
import com.otusfoss.mail.core.newsletters.data.sited
import com.otusfoss.mail.core.tracking.domain.Shipment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

/**
 * Loads one message's `textBody` and `htmlBody` parts and their values with `Email/get` (RFC 8621,
 * sections 4.1.4 and 4.2), as [BODY_PROPERTIES] ask for them, with its files' names and list headers.
 * No content of an attached file comes, a text file's neither. The
 * list loads only previews, so the body comes when a message opens. An email's body never changes,
 * so [cache] keeps the fetched Email object, with only these properties, under its id per login;
 * the message opens again at once and offline. The save runs on [saving] and outlives the open.
 * It is saved with its received time, so trimming old bodies can drop it. Images the HTML shows by
 * `cid:` are not in the Email object: [pictures] keeps them after their first download, so the body
 * comes first and again once they are here. Reading the body, up to a megabyte of HTML per part, and
 * inlining its images runs on [parsing], off the caller's main thread.
 */
class JmapMessageBodies(
    private val connections: JmapConnections,
    private val cache: MailCache = InMemoryMailCache(),
    private val domains: AvatarDomainResolver = PublicSuffixDomainResolver(),
    private val pictures: EmbeddedPictures? = null,
    private val parsing: CoroutineContext = Dispatchers.Default,
    private val trackForwards: Boolean = false,
    private val saving: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    /** Told of the bodies just saved in an account's cache, on [saving]. */
    private val bodiesSaved: suspend (account: MailCache, loginId: String, emails: List<EmailObject>) -> Unit =
        { _, _, _ -> },
) : MessageBodies {
    private val savedBodies = MutableSharedFlow<Pair<String, String>>()

    override fun content(message: MailMessage): Flow<MessageContent?> =
        flow {
            val loginId = message.location.accountId
            val email =
                jmapCallOr(null) {
                    cache.withAccount(loginId) { it.cached(loginId, message.emailId) ?: it.fetched(loginId, message) }
                }
            // The key of a list the user left takes its way out's site, as the Subscriptions page does.
            val body = email?.decoded(message)?.let { it.copy(unsubscribe = it.unsubscribe?.sited(domains)) }
            emit(body)
            if (email == null || body == null) return@flow
            val parts = email.inlineParts(body.html?.html)
            if (parts.isNotEmpty()) emit(withImages(loginId, body, parts))
        }.flowOn(parsing)

    override fun cachedShipment(message: MailMessage): Flow<Shipment?> {
        val loginId = message.location.accountId
        val key = loginId to message.emailId
        // Subscribe before the first read so a prefetch finishing during that read cannot be missed.
        return savedBodies
            .onSubscription { emit(key) }
            .filter { it == key }
            .mapNotNull { cachedBody(loginId, message.emailId) }
            .take(1)
            .map { email -> email.decoded(message)?.takeIf { it.signInCode == null }?.shipment }
            // An unreadable cached message must not keep the inbox from opening.
            .catch { emit(null) }
            .flowOn(parsing)
    }

    private suspend fun cachedBody(
        loginId: String,
        emailId: String,
    ): EmailObject? =
        try {
            cache.withAccount(loginId) { it.cached(loginId, emailId) }
        } catch (expected: CacheStorageException) {
            null
        }

    private fun EmailObject.decoded(message: MailMessage): MessageContent? {
        // Bodies saved before the subject was fetched take it from the list.
        val email = if (subject == null) copy(subject = message.subject) else this
        return jmapCallOr(null) { jmapDecoding { email.toMessageContent(message.sender, trackForwards) } }
    }

    override suspend fun prefetch(messages: List<MailMessage>) {
        messages
            .filter { it.emailId.isNotEmpty() && !isDeviceDraftId(it.emailId) }
            .groupBy({ it.location.accountId }, { it.emailId })
            .forEach { (loginId, emailIds) ->
                try {
                    jmapCallOr(Unit) { cache.withAccount(loginId) { it.prefetch(loginId, emailIds.distinct()) } }
                } catch (expected: CacheStorageException) {
                    // A cache that cannot be read now leaves the bodies to load when they open.
                }
            }
    }

    /**
     * Fetches and saves the first [PREFETCH_COUNT] bodies of [emailIds] the cache lacks. The server
     * is asked for the sizes of their text first, and only the bodies [EmailTextSize] finds small
     * enough come, so a list of long mail costs little data. They come a few at a time and each
     * batch is saved as it arrives, so a prefetch cut short, as when the list changes, keeps what
     * it got.
     */
    private suspend fun MailCache.prefetch(
        loginId: String,
        emailIds: List<String>,
    ) {
        val missing = (emailIds - read(loginId, CacheKind.Body, emailIds).keys).take(PREFETCH_COUNT)
        val account = missing.takeIf { it.isNotEmpty() }?.let { connections.mailAccount(loginId) } ?: return
        missing
            .chunked(account.session.getBatch)
            .flatMap { account.textSizes(it) }
            .filter { it.fitsAhead }
            .map { it.id }
            .chunked(minOf(account.session.getBatch, PREFETCH_BATCH))
            .forEach { batch ->
                val emails =
                    account.connection
                        .call(GetMethod(EmailType, account.id, JmapIds.Of(batch), BODY_PROPERTIES, BODY_ARGUMENTS))
                        .list
                saving.launch { save(loginId, account.id, emails) }
            }
    }

    /** Offline, the message still opens; only `cid:` images that were never downloaded are missing. */
    private suspend fun withImages(
        loginId: String,
        content: MessageContent,
        parts: List<EmailBodyPart>,
    ): MessageContent =
        jmapCallOr(content) {
            cache.withAccount(loginId) { account ->
                val savedAccountId = account.bodyAccount(loginId)
                val loader = MessagePictures(connections, loginId, savedAccountId, pictures)
                val inlined = content.withInlineImages(parts, loader)
                loader.downloadedFrom?.let { accountId ->
                    saving.launch {
                        if (accountId != savedAccountId) account.keepBodyAccount(loginId, accountId)
                        pictures?.fitBudget()
                    }
                }
                inlined
            }
        }

    private suspend fun MailCache.cached(
        loginId: String,
        emailId: String,
    ): EmailObject? =
        objects(loginId, CacheKind.Body, EmailObject.serializer(), listOf(emailId))[emailId]
            // Bodies saved before files were fetched have no attachments list; fetch those again.
            ?.takeIf { it.attachments != null }

    /**
     * The email from the server. It is saved in [cache] for the next open on [saving], after it is
     * returned: the write can wait behind a list sync, and the reader should not.
     */
    private suspend fun MailCache.fetched(
        loginId: String,
        message: MailMessage,
    ): EmailObject? {
        val account = connections.mailAccount(loginId) ?: return null
        val email =
            account.connection
                .call(
                    GetMethod(
                        EmailType,
                        account.id,
                        JmapIds.Of(listOf(message.emailId)),
                        BODY_PROPERTIES,
                        BODY_ARGUMENTS,
                    ),
                ).list
                // Another message's body must not show under this sender.
                .singleOrNull()
                ?.takeIf { it.id == message.emailId }
        if (email != null) saving.launch { save(loginId, account.id, listOf(email)) }
        return email
    }

    /**
     * Keeps [emails] of [accountId] for their next open. A removed account's cache refuses them, which
     * ends the save.
     */
    private suspend fun MailCache.save(
        loginId: String,
        accountId: String,
        emails: List<EmailObject>,
    ) {
        try {
            write(loginId) {
                emails.forEach { putObject(CacheKind.Body, it.id, EmailObject.serializer(), it, it.receivedMillis) }
                putValue(BODY_ACCOUNT, accountId)
                // A body may hold markup the headers lacked, so the Inbox sorts the email again.
                remove(CacheKind.Category, emails.map { it.id })
            }
            emails.forEach { savedBodies.emit(loginId to it.id) }
            bodiesSaved(this, loginId, emails)
        } catch (expected: CacheStorageException) {
            // A fetched body can still be opened without a persistent copy.
        }
    }

    private companion object {
        /** How many listed bodies one prefetch brings at most, about a screen and a half of rows. */
        const val PREFETCH_COUNT = 20

        /** How many bodies one prefetch request brings. */
        const val PREFETCH_BATCH = 5
    }
}

/** The sizes of the text parts of [emailIds], which say what is worth fetching ahead. */
private suspend fun MailAccount.textSizes(emailIds: List<String>) =
    connection
        .call(
            GetMethod(
                EmailTextSize.Type,
                id,
                JmapIds.Of(emailIds),
                EmailTextSize.PROPERTIES,
                EmailTextSize.ARGUMENTS,
            ),
        ).list

/** The mail account the saved bodies and pictures came from, known without asking the server. */
private suspend fun MailCache.bodyAccount(loginId: String): String? =
    try {
        value(loginId, BODY_ACCOUNT)
    } catch (expected: CacheStorageException) {
        null
    }

/** Names [accountId] for bodies a release saved without it, so their pictures are found offline too. */
private suspend fun MailCache.keepBodyAccount(
    loginId: String,
    accountId: String,
) {
    try {
        write(loginId) { putValue(BODY_ACCOUNT, accountId) }
    } catch (expected: CacheStorageException) {
        // The next download tries again.
    }
}

/** The cached value that names the account of the saved bodies. */
private const val BODY_ACCOUNT = "body-account"
