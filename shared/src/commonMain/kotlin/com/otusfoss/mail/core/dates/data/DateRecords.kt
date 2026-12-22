package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.allObjects
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.mail.received
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.verifiedDomain
import com.otusfoss.mail.core.remoteimages.domain.MessageKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlin.coroutines.CoroutineContext
import kotlin.time.Instant

/**
 * Reads the dates in the bodies the device holds and keeps one [DateRecord] per mail beside them,
 * as [CacheKind.Dates]. Only a sender the user's server verified gives dates: [login] names the
 * server and [sites] its domain. A record is final for its finder version, so a mail gets one only
 * when its sender and the server's domain are known for certain. A cache that cannot be read or
 * written ends the work quietly. An account that is removed meanwhile ends it with a cancellation,
 * so nothing of it is saved again.
 *
 * Keeping records and handing them on is one step. A mail with a record is not read again, so a
 * step cut between the two would leave its dates unseen until the app restarts. Nothing but the
 * account's removal cuts it: it runs on when its caller is cancelled.
 */
class DateRecords(
    private val cache: MailCache,
    private val reader: MailDateReader,
    private val sites: ServerSites,
    private val login: suspend (loginId: String) -> JmapLogin?,
    private val work: CoroutineContext = Dispatchers.Default,
) {
    private val steps = CoroutineScope(SupervisorJob() + work)

    /** The mails a run of this process found no record for. */
    private val skipped = MutableStateFlow(emptySet<MessageKey>())

    /** Every saved record of [loginId] by email id; null when the cache cannot be read now. */
    suspend fun saved(loginId: String): Map<String, DateRecord>? =
        quietly(null) {
            cache.withAccount(loginId) { it.allObjects(loginId, CacheKind.Dates, DateRecord.serializer()) }
        }

    /**
     * Reads [emails], whose bodies were just saved in [account], keeps the records beside them and
     * hands those to [found], which runs while the account is held. A mail whose sender or
     * `Authentication-Results` neither its body nor its cached row has gets none, so a later run
     * reads it, and so does every mail while the server's domain is unknown.
     */
    suspend fun read(
        account: MailCache,
        loginId: String,
        emails: List<EmailObject>,
        found: suspend (Map<String, DateRecord>) -> Unit = {},
    ): Map<String, DateRecord> {
        val site = (if (emails.isEmpty()) null else site(loginId)) ?: return emptyMap()
        return inOneStep(loginId) {
            val rows = quietly(emptyMap()) { account.rowsFor(loginId, emails) }
            account.keepRecords(loginId, emails, rows, site).also { if (it.isNotEmpty()) found(it) }
        }
    }

    /**
     * Reads every body on the device that this finder has not read, newest first and a few at a
     * time, and hands each batch's records to [found], which runs while the account is held. A body
     * that gives no record is not read again by this process.
     */
    suspend fun readMissing(
        loginId: String,
        found: suspend (Map<String, DateRecord>) -> Unit,
    ) = quietly(Unit) {
        cache.withAccount(loginId) { account ->
            val site = site(loginId) ?: return@withAccount
            account.unread(loginId).chunked(BATCH).forEach { ids ->
                inOneStep(loginId) {
                    val emails = account.objects(loginId, CacheKind.Body, EmailObject.serializer(), ids).values.toList()
                    // A row that cannot be read now ends the run, so it does not count as a mail without one.
                    val records = account.keepRecords(loginId, emails, account.rowsFor(loginId, emails), site)
                    skipped.update { keys -> keys + ids.filterNot { it in records }.map { MessageKey(loginId, it) } }
                    if (records.isNotEmpty()) found(records)
                }
                yield()
            }
        }
    }

    /** Runs [step] while [loginId] is held, and waits for it. Cancelling the wait leaves it running. */
    private suspend fun <T> inOneStep(
        loginId: String,
        step: suspend () -> T,
    ): T = steps.async { cache.withAccount(loginId) { step() } }.await()

    private suspend fun site(loginId: String): String? = login(loginId)?.let { sites.listed(it) }

    /** The list rows of those [emails] whose body, saved by an earlier version, does not tell their sender. */
    private suspend fun MailCache.rowsFor(
        loginId: String,
        emails: List<EmailObject>,
    ): Map<String, EmailObject> {
        val unnamed = emails.filter { it.from == null || it.authenticationResults == null }.map { it.id }
        return objects(loginId, CacheKind.Email, EmailObject.serializer(), unnamed)
    }

    private suspend fun MailCache.keepRecords(
        loginId: String,
        emails: List<EmailObject>,
        rows: Map<String, EmailObject>,
        site: String,
    ): Map<String, DateRecord> {
        val records =
            withContext(work) {
                emails
                    .mapNotNull { email -> record(email.namedBy(rows[email.id]), site)?.let { email.id to it } }
                    .toMap()
            }
        quietly(Unit) { keep(loginId, records) }
        return records
    }

    private suspend fun record(
        email: EmailObject,
        site: String,
    ): DateRecord? {
        // Null means that it was never read from the server; a server that added none gives an empty list.
        val arrived = email.received?.takeIf { email.from != null && email.authenticationResults != null }
        val verified = email.verifiedDomain(site)
        // A sender writes from several subdomains, so mails count by the domain it registered.
        val sender = verified?.let { sites.of(it) }
        if (arrived == null || (verified != null && sender == null)) return null
        val found = reader.read(email)
        // Anyone can write an unverified address, so such a mail gives no date and takes none back.
        val trusted = if (sender == null) FoundDates(codeLifetime = found.codeLifetime) else found
        return DateRecord(DATE_FINDER_VERSION, arrived.toEpochMilliseconds(), sender, trusted)
    }

    /** The ids of the bodies without a record of this finder that are still worth reading, newest first. */
    private suspend fun MailCache.unread(loginId: String): List<String> =
        withContext(work) {
            val read =
                allObjects(loginId, CacheKind.Dates, DateRecord.serializer())
                    .filterValues { it.version == DATE_FINDER_VERSION }
                    .keys
            ids(loginId, CacheKind.Body).filterNot { it in read || MessageKey(loginId, it) in skipped.value }
        }

    private suspend fun MailCache.keep(
        loginId: String,
        records: Map<String, DateRecord>,
    ) {
        if (records.isEmpty()) return
        val zone = TimeZone.currentSystemDefault()
        write(loginId) {
            records.forEach { (id, record) ->
                putObject(CacheKind.Dates, id, DateRecord.serializer(), record, record.keptFrom(zone))
            }
        }
    }
}

private fun EmailObject.namedBy(row: EmailObject?): EmailObject =
    if (row == null) {
        this
    } else {
        copy(
            from = from ?: row.from,
            subject = subject ?: row.subject,
            authenticationResults = authenticationResults ?: row.authenticationResults,
        )
    }

/**
 * The time [MailCache.trim] goes by for this record: the end of its last date's day in [zone], or
 * its arrival when that is later. A mail that names a booking, for a date or to call it off, stays
 * as long as a later mail can move that booking, which is as far as the finder looks. Mails about
 * one booking count against each other, so none of them may go before the others. A mail that takes
 * a date back stays as long, since that date can be months ahead.
 */
private fun DateRecord.keptFrom(zone: TimeZone): Long {
    val bookingUntil =
        Instant
            .fromEpochMilliseconds(arrived)
            .toLocalDateTime(zone)
            .date
            .plus(YEARS_AHEAD, DateTimeUnit.YEAR)
            .takeIf {
                found.withdrawals.isNotEmpty() || found.calledOff.isNotEmpty() ||
                    found.dates.any { it.booking != null }
            }
    val lastDay = (found.dates.map { it.day } + listOfNotNull(bookingUntil)).maxOrNull() ?: return arrived
    return maxOf(
        arrived,
        lastDay
            .plus(1, DateTimeUnit.DAY)
            .atStartOfDayIn(zone)
            .toEpochMilliseconds(),
    )
}

private inline fun <T> quietly(
    otherwise: T,
    work: () -> T,
): T =
    try {
        work()
    } catch (expected: CacheStorageException) {
        otherwise
    }

private const val BATCH = 5
