package com.otusfoss.mail.core.dates.data

import com.otusfoss.core.jmap.JmapClient
import com.otusfoss.core.jmap.JmapConnections
import com.otusfoss.core.jmap.login.JmapLogin
import com.otusfoss.core.storage.InMemoryStringMapStore
import com.otusfoss.core.storage.StringMapStore
import com.otusfoss.mail.core.cache.AccountMailCache
import com.otusfoss.mail.core.cache.InMemoryMailCache
import com.otusfoss.mail.core.dates.domain.ReadAhead
import com.otusfoss.mail.core.dates.domain.ReadAheadStore
import com.otusfoss.mail.core.mail.EmailBodyPart
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mailbox.Mailboxes
import com.otusfoss.mail.core.messages.data.ServerSites
import com.otusfoss.mail.core.remoteimages.data.TestClock
import com.otusfoss.mail.core.storage.DeviceStore
import com.otusfoss.mail.testing.ADA_LOGIN
import com.otusfoss.mail.testing.adaLogins
import kotlinx.io.IOException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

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

/** A device store that fails each write while [full], as a full disk does. */
internal class FullableStore(
    private val map: StringMapStore = InMemoryStringMapStore(),
) : StringMapStore by map {
    var full = false

    override fun write(values: Map<String, String>) {
        if (full) throw IOException("No space left on device")
        map.write(values)
    }
}

/**
 * Reading ahead against [server] for Ada and [others]. The device's cache and where each login
 * stands live here, so another [ahead] is the app started again.
 */
internal class AheadHarness(
    vararg others: JmapLogin,
) {
    val server = AheadServer()
    val logins = adaLogins(*others)
    val stored = InMemoryMailCache()
    val cache = AccountMailCache(stored)
    val clock = TestClock(NOW)
    val disk = FullableStore()
    val states: DeviceStore<String, ReadAhead> = DeviceStore(disk, ReadAheadStore)
    val connections = JmapConnections(JmapClient(server.engine), logins)
    var reach = AheadReach.Everything

    fun ahead(): DatesAhead {
        val sites = ServerSites(testSuffixes())
        val records = dateRecords(cache, sites)
        return DatesAhead(
            connections,
            cache,
            Mailboxes(cache),
            sites,
            states,
            { reach },
            { account, loginId, emails -> records.read(account, loginId, emails) },
            clock = clock,
        )
    }

    /** The ids of the mails of [loginId] with a date record. */
    suspend fun read(loginId: String = "ada"): Set<String> = stored.records(loginId).keys
}
