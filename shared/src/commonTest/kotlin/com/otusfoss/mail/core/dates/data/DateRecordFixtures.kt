package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.avatar.PublicSuffixDomainResolver
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.CacheWrite
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.dates.domain.DateRecord
import com.otusfoss.mail.core.mail.EmailAddress
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.allObjects
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.messages.data.receivedMillis
import com.otusfoss.mail.core.remoteimages.data.TestClock
import com.otusfoss.mail.testing.ADA_LOGIN
import kotlinx.datetime.TimeZone

/** The server's domain the made-up mail of these tests arrives through: that of [ADA_LOGIN]. */
internal const val SITE = "example.org"

/** A short Public Suffix List, since a JVM test cannot read the bundled one. */
internal fun testSuffixes(): PublicSuffixDomainResolver = PublicSuffixDomainResolver { "ch\ncom\norg" }

internal const val BILL = "Payable by 29 January 2027"
internal const val CODE = "Your sign-in code is 482913. It is valid for 10 minutes."

/** A mail from a ticket shop at [domain] whose address the server verified, unless [verified] is false. */
internal fun shopMail(
    id: String = "m1",
    text: String = BILL,
    verified: Boolean = true,
    subject: String = "Your invoice",
    domain: String = "tickets.example.ch",
): EmailObject =
    dateMail(plain = text, subject = subject).copy(
        id = id,
        from = listOf(EmailAddress(email = "billing@$domain")),
        authenticationResults =
            listOf("mx.$SITE; dmarc=${if (verified) "pass" else "fail"} header.from=$domain"),
    )

/** A [shopMail] whose [html] holds booking data. */
internal fun bookingMail(
    id: String,
    html: String,
    domain: String = "tickets.example.ch",
): EmailObject =
    dateMail(html = html).let { written ->
        shopMail(id, domain = domain)
            .copy(textBody = written.textBody, htmlBody = written.htmlBody, bodyValues = written.bodyValues)
    }

internal fun dateRecords(
    cache: MailCache,
    sites: ServerSites = ServerSites(testSuffixes()),
    login: suspend (String) -> JmapLogin? = { ADA_LOGIN },
): DateRecords = DateRecords(cache, MailDateReader({ TimeZone.UTC }, clock = TestClock(NOW)), sites, login)

internal suspend fun MailCache.saveBodies(
    vararg emails: EmailObject,
    loginId: String = "ada",
) = write(loginId) {
    emails.forEach { putObject(CacheKind.Body, it.id, EmailObject.serializer(), it, it.receivedMillis) }
}

internal suspend fun MailCache.saveRow(
    email: EmailObject,
    loginId: String = "ada",
) = write(loginId) { putObject(CacheKind.Email, email.id, EmailObject.serializer(), email, email.receivedMillis) }

internal suspend fun MailCache.records(loginId: String = "ada"): Map<String, DateRecord> =
    allObjects(loginId, CacheKind.Dates, DateRecord.serializer())

/** A cache whose reads or writes fail as a full or broken disk does. */
internal class BrokenCache(
    private val stored: MailCache = InMemoryMailCache(),
    var readsFail: Boolean = false,
    var writesFail: Boolean = false,
) : MailCache by stored {
    override suspend fun read(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Map<String, String> = if (readsFail) broken() else stored.read(loginId, kind, ids)

    override suspend fun held(
        loginId: String,
        kind: CacheKind,
        ids: Collection<String>,
    ): Set<String> = if (readsFail) broken() else stored.held(loginId, kind, ids)

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String> = if (readsFail) broken() else stored.readAll(loginId, kind)

    override suspend fun ids(
        loginId: String,
        kind: CacheKind,
    ): Set<String> = if (readsFail) broken() else stored.ids(loginId, kind)

    /** Fails the next write alone, as a database that is locked for a moment. */
    var nextWriteFails = false

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) {
        val fails = writesFail || nextWriteFails
        nextWriteFails = false
        if (fails) broken()
        stored.write(loginId, changes)
    }

    private fun broken(): Nothing =
        throw CacheStorageException(IllegalStateException("The database is locked"), transient = true)
}
