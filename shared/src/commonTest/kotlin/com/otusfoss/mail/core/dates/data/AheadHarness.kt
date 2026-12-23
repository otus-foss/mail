package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.DateJudge
import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.remoteimages.data.TestClock
import com.otusfoss.mail.core.storage.decodedOrNull
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.adaLogins
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlin.time.TestTimeSource

/** When the tests read ahead. */
internal val NOW: Instant = Instant.parse("2027-01-05T12:00:00Z")

/** A second login at a server of its own name, which can be out of reach by itself. */
internal val BOB = ADA_LOGIN.copy(id = "bob", sessionUrl = "https://away.example.org/.well-known/jmap", name = "Bob")

/** A mail in [folder] that came [ago], from a verified sender, with [text] as its plain body. */
internal fun aheadMail(
    id: String,
    ago: Duration = 1.days,
    folder: String = "a",
    text: String = BILL,
    subject: String = "Your invoice",
    size: Long = text.length.toLong(),
): EmailObject {
    val part = EmailBodyPart("plain", type = "text/plain", size = size)
    return shopMail(id, text, subject = subject).copy(
        receivedAt = (NOW - ago).toString(),
        mailboxIds = mapOf(folder to true),
        attachments = emptyList(),
        textBody = listOf(part),
        htmlBody = listOf(part),
    )
}

/** [aheadMail] with a calendar file, which the server knows by the mail's id. */
internal fun fileMail(
    id: String,
    ago: Duration = 1.days,
): EmailObject =
    aheadMail(id, ago).copy(
        attachments = listOf(EmailBodyPart("2", "ticket.ics", "text/calendar", "b-$id", 900)),
    )

/**
 * Reading ahead against [server] for Ada and [others]. The device's cache lives here, so another
 * [ahead] is the app started again.
 */
internal class AheadHarness(
    vararg others: JmapLogin,
) {
    val server = AheadServer()
    val logins = adaLogins(*others)
    var stored = BrokenCache()
        private set
    var cache = AccountMailCache(stored)
        private set
    val clock = TestClock(NOW)

    /** How long requests seem to take, which [passFor] moves on. */
    val time = TestTimeSource()
    val connections = JmapConnections(JmapClient(server.engine), logins)
    var reach = AheadReach.Everything

    /** What judges the days the finder leaves open; null while there is none. */
    var judge: DateJudge? = null

    /** One run of the app: the dates it reads ahead, and the calendar files they wait for. */
    inner class Run {
        private val sites = ServerSites(testSuffixes())
        val records = dateRecords(cache, sites)
        val files =
            DateFiles(records, JmapCalendarFiles(connections), found = { _, _ -> }, time = time) { TimeZone.UTC }
        val ahead =
            DatesAhead(connections, cache, Mailboxes(cache), sites, {
                reach
            }, ::keep, judge = { judge?.version }, clock = clock, time = time)

        /** As `DateServices.bodiesSaved` keeps what was read. */
        private suspend fun keep(
            account: MailCache,
            loginId: String,
            emails: List<EmailObject>,
        ) {
            val made = records.read(account, loginId, emails, judge) { files.note(loginId, it) }
            files.read(loginId, made.filterValues { it.awaitsFile }.keys)
        }
    }

    fun ahead(): DatesAhead = Run().ahead

    private var later = 0

    /** A pass that also finds a new mail, so the server gives a body in it. */
    suspend fun passWithNewMail(ahead: DatesAhead) {
        server.add(aheadMail("later${++later}", ago = Duration.ZERO))
        ahead.pass()
    }

    /** Loses the cache's database while everything else the device keeps stays. */
    fun loseCache() {
        stored = BrokenCache()
        cache = AccountMailCache(stored)
    }

    /** The ids of the mails of [loginId] whose calendar file was not read yet. */
    suspend fun waiting(loginId: String = "ada"): Set<String> =
        stored.records(loginId).filterValues { it.awaitsFile }.keys

    /** Where [loginId] stands in reading ahead; null before its first pass and once lost. */
    suspend fun place(loginId: String = "ada"): ReadAhead? =
        stored.value(loginId, READ_AHEAD_PLACE)?.decodedOrNull(ReadAhead.serializer())

    /** Writes [state] as where Ada stands, or with null loses her place alone. */
    suspend fun stand(state: ReadAhead?) =
        stored.write("ada") {
            putValue(READ_AHEAD_PLACE, state?.let { JmapJson.encodeToString(ReadAhead.serializer(), it) })
        }

    /** The ids of the mails of [loginId] with a date record. */
    suspend fun read(loginId: String = "ada"): Set<String> = stored.records(loginId).keys
}
