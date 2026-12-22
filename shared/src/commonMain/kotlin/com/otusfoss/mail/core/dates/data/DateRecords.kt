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
import kotlinx.coroutines.Dispatchers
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
 */
class DateRecords(
    private val cache: MailCache,
    private val reader: MailDateReader,
    private val sites: ServerSites,
    private val login: suspend (loginId: String) -> JmapLogin?,
    private val work: CoroutineContext = Dispatchers.Default,
) {
    /** Every saved record of [loginId] by email id; null when the cache cannot be read now. */
    suspend fun saved(loginId: String): Map<String, DateRecord>? =
        quietly(null) {
            cache.withAccount(loginId) { it.allObjects(loginId, CacheKind.Dates, DateRecord.serializer()) }
        }

    /**
     * Reads [emails], whose bodies were just saved in [account], and keeps the records beside them.
     * A mail whose sender or `Authentication-Results` neither its body nor its cached row has gets
     * none, so a later run reads it, and so does every mail while the server's domain is unknown.
     */
    suspend fun read(
        account: MailCache,
        loginId: String,
        emails: List<EmailObject>,
    ): Map<String, DateRecord> {
        val site = (if (emails.isEmpty()) null else login(loginId))?.let { sites.listed(it) } ?: return emptyMap()
        // A body saved by an earlier version lacks what tells its sender, which the list's row may have.
        val unnamed = emails.filter { it.from == null || it.authenticationResults == null }.map { it.id }
        val rows =
            quietly(emptyMap()) {
                account.objects(loginId, CacheKind.Email, EmailObject.serializer(), unnamed)
            }
        val records =
            withContext(work) {
                emails
                    .mapNotNull { email -> record(email.namedBy(rows[email.id]), site)?.let { email.id to it } }
                    .toMap()
            }
        quietly(Unit) { account.keep(loginId, records) }
        return records
    }

    /**
     * Reads every body on the device that this finder has not read, newest first and a few at a
     * time, and hands each batch's records to [found]. [found] runs while the account is held, so
     * a removal cancels it.
     */
    suspend fun readMissing(
        loginId: String,
        found: suspend (Map<String, DateRecord>) -> Unit,
    ) = quietly(Unit) {
        cache.withAccount(loginId) { account ->
            account.unread(loginId).chunked(BATCH).forEach { ids ->
                val bodies = account.objects(loginId, CacheKind.Body, EmailObject.serializer(), ids)
                val records = read(account, loginId, bodies.values.toList())
                if (records.isNotEmpty()) found(records)
                yield()
            }
        }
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

    /** The ids of the bodies without a record of this finder, newest first. */
    private suspend fun MailCache.unread(loginId: String): List<String> {
        val read =
            allObjects(loginId, CacheKind.Dates, DateRecord.serializer())
                .filterValues { it.version == DATE_FINDER_VERSION }
                .keys
        return ids(loginId, CacheKind.Body).filterNot { it in read }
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
 * one booking count against each other, so none of them may go before the others.
 */
private fun DateRecord.keptFrom(zone: TimeZone): Long {
    val bookingUntil =
        Instant
            .fromEpochMilliseconds(arrived)
            .toLocalDateTime(zone)
            .date
            .plus(YEARS_AHEAD, DateTimeUnit.YEAR)
            .takeIf { found.calledOff.isNotEmpty() || found.dates.any { it.booking != null } }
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
