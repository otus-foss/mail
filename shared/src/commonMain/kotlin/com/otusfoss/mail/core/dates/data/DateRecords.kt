package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.cache.withAccount
import com.otusfoss.mail.core.dates.domain.DATE_FINDER_VERSION
import com.otusfoss.mail.core.dates.domain.DateFile
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.dates.domain.FoundDates
import com.otusfoss.mail.core.dates.domain.UNJUDGED
import com.otusfoss.mail.core.dates.domain.YEARS_AHEAD
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.allObjects
import com.otusfoss.mail.core.mail.objects
import com.otusfoss.mail.core.mail.putObject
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
     * reads it, and so does every mail while the server's domain is unknown. The days the finder
     * knows no words for go to [judge].
     */
    internal suspend fun read(
        account: MailCache,
        loginId: String,
        emails: List<EmailObject>,
        judge: DateJudge? = null,
        found: suspend (Map<String, DateRecord>) -> Unit = {},
    ): Map<String, DateRecord> {
        val site = (if (emails.isEmpty()) null else site(loginId)) ?: return emptyMap()
        return emails
            .chunked(judge.mailsAtOnce(emails.size))
            .flatMap { few ->
                inOneStep(loginId) {
                    val rows = quietly(emptyMap()) { account.rowsFor(loginId, few) }
                    account.keepRecords(loginId, few, rows, site, judge).also { if (it.isNotEmpty()) found(it) }
                }.toList()
            }.toMap()
    }

    /**
     * Reads every body on the device that this finder and [judge] have not read, newest first and a few
     * at a time, and hands each batch's records to [found], which runs while the account is held. A body
     * that gives no record is not read again by this process. Tells whether it got through all of them,
     * which it does not while the cache or the server's domain cannot be read.
     */
    internal suspend fun readMissing(
        loginId: String,
        judge: DateJudge? = null,
        found: suspend (Map<String, DateRecord>) -> Unit,
    ): Boolean =
        quietly(false) {
            cache.withAccount(loginId) { account ->
                val site = site(loginId) ?: return@withAccount false
                account.unread(loginId, judge).chunked(judge.mailsAtOnce(BATCH)).forEach { ids ->
                    inOneStep(loginId) {
                        val records = account.readBodies(loginId, ids, site, judge)
                        if (records.isNotEmpty()) found(records)
                    }
                    yield()
                }
                true
            }
        }

    /** Those records of [ids] whose calendar file the server is still to be asked about. */
    suspend fun awaitingFiles(
        loginId: String,
        ids: List<String>,
    ): Map<String, DateRecord> =
        cache.withAccount(loginId) { account ->
            account.objects(loginId, CacheKind.Dates, DateRecord.serializer(), ids).filterValues { it.awaitsFile }
        }

    /**
     * Keeps what the server [read] in the calendar files of these mails in the records that still
     * wait for it, and hands those to [found], in one step as [read] does.
     */
    suspend fun addFiles(
        loginId: String,
        read: Map<String, FoundDates>,
        found: suspend (Map<String, DateRecord>) -> Unit,
    ) = inOneStep(loginId) { account ->
        val records =
            account
                .objects(loginId, CacheKind.Dates, DateRecord.serializer(), read.keys.toList())
                .filterValues { it.awaitsFile }
                .mapValues { (id, record) -> record.withFile(read.getValue(id)) }
        quietly(Unit) { account.keep(loginId, records) }
        if (records.isNotEmpty()) found(records)
    }

    /** Runs [step] while [loginId] is held, and waits for it. Cancelling the wait leaves it running. */
    private suspend fun <T> inOneStep(
        loginId: String,
        step: suspend (MailCache) -> T,
    ): T = steps.async { cache.withAccount(loginId) { step(it) } }.await()

    private suspend fun site(loginId: String): String? = login(loginId)?.let { sites.listed(it) }

    private suspend fun MailCache.readBodies(
        loginId: String,
        ids: List<String>,
        site: String,
        judge: DateJudge?,
    ): Map<String, DateRecord> {
        val emails = objects(loginId, CacheKind.Body, EmailObject.serializer(), ids).values.toList()
        // A row that cannot be read now ends the run, so it does not count as a mail without one.
        val records = keepRecords(loginId, emails, rowsFor(loginId, emails), site, judge)
        skipped.update { keys -> keys + ids.filterNot { it in records }.map { MessageKey(loginId, it) } }
        return records
    }

    private suspend fun MailCache.keepRecords(
        loginId: String,
        emails: List<EmailObject>,
        rows: Map<String, EmailObject>,
        site: String,
        judge: DateJudge?,
    ): Map<String, DateRecord> {
        val before =
            quietly(emptyMap()) { objects(loginId, CacheKind.Dates, DateRecord.serializer(), emails.map { it.id }) }
        val records =
            withContext(work) {
                emails
                    .mapNotNull { email ->
                        record(email.namedBy(rows[email.id]), site, judge)?.let {
                            email.id to
                                it.keeping(before[email.id])
                        }
                    }.toMap()
            }
        quietly(Unit) { keep(loginId, records) }
        return records
    }

    private suspend fun record(
        email: EmailObject,
        site: String,
        judge: DateJudge?,
    ): DateRecord? {
        // Null means that it was never read from the server; a server that added none gives an empty list.
        val arrived = email.received?.takeIf { email.from != null && email.authenticationResults != null }
        val verified = email.verifiedDomain(site)
        // A sender writes from several subdomains, so mails count by the domain it registered.
        val sender = verified?.let { sites.of(it) }
        if (arrived == null || (verified != null && sender == null)) return null
        // Anyone can write an unverified address, so such a mail gives no date and takes none back.
        val read =
            if (sender == null) {
                MailReading(FoundDates(codeLifetime = reader.read(email).codeLifetime))
            } else {
                reader.read(email, judge)
            }
        val file = sender?.let { reader.calendarFile(email) }?.let { DateFile(it) }
        return DateRecord(DATE_FINDER_VERSION, arrived.toEpochMilliseconds(), sender, read.found, file, read.judge)
    }

    /** The ids of the bodies this finder and [judge] still have to read, newest first. */
    private suspend fun MailCache.unread(
        loginId: String,
        judge: DateJudge?,
    ): List<String> =
        withContext(work) {
            val read =
                allObjects(loginId, CacheKind.Dates, DateRecord.serializer())
                    .filterValues { it.isReadBy(judge?.version) }
                    .keys
            ids(loginId, CacheKind.Body).filterNot { it in read || MessageKey(loginId, it) in skipped.value }
        }
}

/** The list rows of those [emails] whose body, saved by an earlier version, does not tell their sender. */
private suspend fun MailCache.rowsFor(
    loginId: String,
    emails: List<EmailObject>,
): Map<String, EmailObject> {
    val unnamed = emails.filter { it.from == null || it.authenticationResults == null }.map { it.id }
    return objects(loginId, CacheKind.Email, EmailObject.serializer(), unnamed)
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

/**
 * This reading with what [before] has and it lacks: what the server read in the same file, which is
 * not asked for again, and what a judge said of the days that are left open now.
 */
private fun DateRecord.keeping(before: DateRecord?): DateRecord {
    val read = before?.file?.takeIf { it.blobId == file?.blobId }?.found
    val judged = before?.takeIf { judge == UNJUDGED && it.version == version && it.judge != null }
    val kept = if (judged == null) this else copy(found = found.copy(dates = judged.found.dates), judge = judged.judge)
    return if (read == null) kept else kept.withFile(read)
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
 * The time [MailCache.trim] goes by for this record. A record that only tells of a code goes by its
 * arrival. Any other speaks for the conversation's older mail, whose dates can be as far ahead as
 * the finder looks, and a later mail can move a booking that long. So it stays until then, or until
 * its own last date is over. If it went first, a replaced or removed date would show again. One whose
 * calendar file the server has not answered for yet can still turn out to be such a record.
 */
private fun DateRecord.keptFrom(zone: TimeZone): Long {
    val speaks = found.dates.isNotEmpty() || found.calledOff.isNotEmpty() || found.withdrawals.isNotEmpty()
    if (!speaks && !awaitsFile) return arrived
    val asFarAsDatesGo =
        Instant
            .fromEpochMilliseconds(arrived)
            .toLocalDateTime(zone)
            .date
            .plus(YEARS_AHEAD, DateTimeUnit.YEAR)
    return (found.dates.map { it.day } + asFarAsDatesGo)
        .max()
        .plus(1, DateTimeUnit.DAY)
        .atStartOfDayIn(zone)
        .toEpochMilliseconds()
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

/** How many mails one step takes. A judge needs about a second for each, and a step cannot be cut. */
private fun DateJudge?.mailsAtOnce(withoutJudge: Int): Int = if (this == null) withoutJudge else 1

private const val BATCH = 5
