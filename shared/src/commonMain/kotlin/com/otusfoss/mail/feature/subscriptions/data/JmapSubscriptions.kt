package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.avatar.AvatarDomainResolver
import com.otusfoss.core.jmap.GetMethod
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapIds
import com.otusfoss.core.jmap.jmapCallOr
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.jmap.login.LoginStoreException
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.EmailType
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.allObjects
import com.otusfoss.mail.core.mail.mailAccount
import com.otusfoss.mail.core.mail.withMailAccount
import com.otusfoss.mail.core.mailbox.MailFolder
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.boxes
import com.otusfoss.mail.core.messages.domain.DraftRepository
import com.otusfoss.mail.core.messages.domain.SendIdentity
import com.otusfoss.mail.core.newsletters.data.ListAddresses
import com.otusfoss.mail.feature.subscriptions.domain.NewsletterMail
import com.otusfoss.mail.feature.subscriptions.domain.Subscription
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionLoad
import com.otusfoss.mail.feature.subscriptions.domain.SubscriptionSource
import com.otusfoss.mail.feature.subscriptions.domain.subscriptions
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * Newsletters from the mail of the last [LOOKBACK]: each account's [NewsletterScan], which is kept
 * on the device for the next start, and the list rows synced since.
 */
internal class JmapSubscriptions(
    private val connections: JmapConnections,
    private val cache: MailCache,
    private val mailboxes: Mailboxes,
    private val sites: ServerSites,
    private val drafts: DraftRepository,
    domains: AvatarDomainResolver,
    private val clock: Clock = Clock.System,
    private val zone: () -> TimeZone = TimeZone::currentSystemDefault,
) : SubscriptionSource {
    private val addresses = ListAddresses(domains)

    override suspend fun cached(): List<Subscription> =
        try {
            connections.savedLogins().flatMap { held(it) }.subscriptions()
        } catch (expected: LoginStoreException) {
            emptyList()
        }

    override fun load(): Flow<SubscriptionLoad> =
        channelFlow {
            val logins = connections.savedLogins()
            val lock = Mutex()
            val accounts = logins.associate { it.id to AccountLoad() }.toMutableMap()
            logins.forEach { login ->
                launch {
                    read(login) { account ->
                        lock.withLock {
                            accounts[login.id] = account
                            send(accounts.merged())
                        }
                    }
                }
            }
        }

    override suspend fun reread(mail: NewsletterMail): NewsletterMail? =
        connections.withMailAccount(mail.message.location.accountId) { account ->
            // It may have gone to Spam or Trash since the row was read, on another device.
            val bins = mailboxes.of(account).bins
            account.connection
                .call(
                    GetMethod(EmailType, account.id, JmapIds.Of(listOf(mail.message.emailId)), NEWSLETTER_PROPERTIES),
                ).list
                .firstOrNull { it.outside(bins) }
                ?.let { owner(account.login, drafts.identities(account.login.id)).mail(it) }
        }

    /** Reads [login]'s mail, telling [onLoad] after each page, and last with all of it. */
    private suspend fun read(
        login: JmapLogin,
        onLoad: suspend (AccountLoad) -> Unit,
    ) {
        val all = jmapCallOr(null) { scan(connections.mailAccount(login), onLoad) }
        onLoad(AccountLoad(all ?: held(login), Instant.DISTANT_PAST, failed = all == null))
    }

    private suspend fun scan(
        account: MailAccount,
        onLoad: suspend (AccountLoad) -> Unit,
    ): List<NewsletterMail> {
        val owner = owner(account.login, drafts.identities(account.login.id))
        return cache.withAccount(account.login.id) { kept ->
            val bins = mailboxes.of(account).bins
            val scan = NewsletterScan(account, bins, clock.now() - LOOKBACK)
            val last = kept.lastScan(account)
            val now = last?.let { scan.readNew(it) } ?: scan.readAll(owner, onLoad)
            try {
                kept.keepScan(account, now, replaced = last)
            } catch (expected: CacheStorageException) {
                // A full device keeps no copy for next time; what the server said still shows.
            }
            now.newsletters.values.mapNotNull { owner.mail(it) }
        }
    }

    private suspend fun NewsletterScan.readAll(
        owner: NewsletterOwner,
        onLoad: suspend (AccountLoad) -> Unit,
    ): LastScan {
        val emails = mutableListOf<EmailObject>()
        val found = mutableListOf<NewsletterMail>()
        val state =
            read { page, more ->
                emails += page
                found += page.mapNotNull { owner.mail(it) }
                val readTo = page.lastOrNull()?.received
                if (more && readTo != null) onLoad(AccountLoad(found.toList(), readTo))
            }
        return LastScan(state, emails)
    }

    /** [login]'s newsletter mail on the device: the last scan's, and the list rows synced since. */
    private suspend fun held(login: JmapLogin): List<NewsletterMail> =
        try {
            val owner = owner(login, drafts.keptIdentities(login.id))
            cache.withAccount(login.id) { kept ->
                val bins = mailboxes.cached(login.id).bins
                val scanned = kept.newsletters(login.id)
                val listed = kept.allObjects(login.id, CacheKind.Email, EmailObject.serializer())
                val since = clock.now() - LOOKBACK
                // A list row knows the folders the email is in now; the scan knows all of its headers.
                (listed + scanned.mapValues { (id, email) -> email.inFoldersOf(listed[id]) })
                    .values
                    .filter { it.outside(bins) }
                    .mapNotNull { owner.mail(it) }
                    .filter { it.received >= since }
            }
        } catch (expected: CacheStorageException) {
            emptyList()
        }

    private suspend fun owner(
        login: JmapLogin,
        identities: List<SendIdentity>,
    ) = NewsletterOwner(
        login,
        sites.find(login),
        zone(),
        addresses,
        identities.map { it.sender.address } + login.username,
    )

    private companion object {
        val LOOKBACK = 365.days
    }
}

/** What one account's load has read: its newsletter mail, and back to when it has read. */
private class AccountLoad(
    val mail: List<NewsletterMail> = emptyList(),
    val readTo: Instant = Instant.DISTANT_FUTURE,
    val failed: Boolean = false,
)

/**
 * Every account's newsletters. Only those newer than what every account has read back to, so a
 * later page or account adds rows below the ones shown and none moves.
 */
private fun Map<String, AccountLoad>.merged(): SubscriptionLoad {
    val from = values.maxOfOrNull { it.readTo } ?: Instant.DISTANT_PAST
    return SubscriptionLoad(
        found = values.flatMap { it.mail }.subscriptions().takeWhile { it.newest.received >= from },
        failedAccounts = filterValues { it.failed }.keys,
    )
}

private fun EmailObject.inFoldersOf(row: EmailObject?): EmailObject =
    if (row == null) this else copy(mailboxIds = row.mailboxIds)

/** Whether a folder besides Trash and Spam holds this email. */
private fun EmailObject.outside(bins: Set<String>): Boolean = boxes.any { it !in bins }

private val List<MailFolder>.bins: Set<String>
    get() = filter { it.isBin }.map { it.id }.toSet()
