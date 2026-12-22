package com.otusfoss.mail.core.dates.data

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
import com.otusfoss.mail.core.messages.data.receivedMillis
import kotlinx.datetime.TimeZone

/** The server's domain the made-up mail of these tests arrives through. */
internal const val SITE = "example.org"

internal const val BILL = "Payable by 29 January 2027"
internal const val CODE = "Your sign-in code is 482913. It is valid for 10 minutes."

/** A mail from a ticket shop whose address the server verified, unless [verified] is false. */
internal fun shopMail(
    id: String = "m1",
    text: String = BILL,
    verified: Boolean = true,
    subject: String = "Your invoice",
): EmailObject =
    dateMail(plain = text, subject = subject).copy(
        id = id,
        from = listOf(EmailAddress(email = "billing@tickets.example.ch")),
        authenticationResults =
            listOf("mx.$SITE; dmarc=${if (verified) "pass" else "fail"} header.from=tickets.example.ch"),
    )

internal fun dateRecords(
    cache: MailCache,
    site: suspend (String) -> String = { SITE },
): DateRecords = DateRecords(cache, MailDateReader(zone = { TimeZone.UTC }), site)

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

    override suspend fun readAll(
        loginId: String,
        kind: CacheKind,
    ): Map<String, String> = if (readsFail) broken() else stored.readAll(loginId, kind)

    override suspend fun ids(
        loginId: String,
        kind: CacheKind,
    ): Set<String> = if (readsFail) broken() else stored.ids(loginId, kind)

    override suspend fun write(
        loginId: String,
        changes: CacheWrite.() -> Unit,
    ) = if (writesFail) broken() else stored.write(loginId, changes)

    private fun broken(): Nothing = throw CacheStorageException(IllegalStateException("The disk is full"))
}
