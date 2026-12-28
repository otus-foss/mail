package com.otusfoss.mail.feature.subscriptions.data

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.cache.CacheKind
import com.otusfoss.mail.core.cache.CacheStorageException
import com.otusfoss.mail.core.cache.MailCache
import com.otusfoss.mail.core.mail.EmailObject
import com.otusfoss.mail.core.mail.MailAccount
import com.otusfoss.mail.core.mail.allObjects
import com.otusfoss.mail.core.mail.putObject
import com.otusfoss.mail.core.storage.decodedOrNull
import kotlinx.serialization.Serializable

/**
 * All the mail a complete [NewsletterScan] read, so the next one asks only for what is new. The
 * properties it reads never change, except for the folders (RFC 8621, section 4.1).
 */
internal class LastScan(
    /** The `Email` state the scan matched. */
    val state: String,
    val newsletters: Map<String, EmailObject>,
    /** The `receivedAt` of the mail that is from no list, by email id. */
    val others: Map<String, String>,
) {
    constructor(state: String, emails: List<EmailObject>) : this(
        state,
        newsletters = emails.filter { it.fromList }.associateBy { it.id },
        others = emails.filterNot { it.fromList }.associate { it.id to it.receivedAt },
    )

    /** The `receivedAt` of every email, by id. */
    val received: Map<String, String> = others + newsletters.mapValues { it.value.receivedAt }

    /** The newest [SAMPLE] emails and as many spread over the rest, to check with [names]. */
    fun sampleIds(): List<String> {
        val newestFirst = received.keys.sortedByDescending { received[it] }
        val rest = newestFirst.drop(SAMPLE)
        return newestFirst.take(SAMPLE) + rest.chunked(rest.size / SAMPLE + 1) { it.last() }
    }

    /** Whether the ids of this scan still name the same mail, going by the server's [sample] of it. */
    fun names(sample: List<EmailObject>): Boolean =
        sample.isNotEmpty() && sample.all { it.receivedAt == received[it.id] }

    private companion object {
        const val SAMPLE = 10
    }
}

/**
 * The scan kept for [account]; null without one, and when it read another account of the login or
 * other properties than this release does. A newsletter that is no longer kept counts as not read.
 */
internal suspend fun MailCache.lastScan(account: MailAccount): LastScan? =
    try {
        value(account.login.id, SCAN_VALUE)
            ?.decodedOrNull(KeptScan.serializer())
            ?.takeIf { it.accountId == account.id && it.properties == NEWSLETTER_PROPERTIES }
            ?.let { LastScan(it.state, newsletters(account.login.id), it.others) }
    } catch (expected: CacheStorageException) {
        null
    }

/** The newsletter emails of the last scan, by id. */
internal suspend fun MailCache.newsletters(loginId: String): Map<String, EmailObject> =
    allObjects(loginId, CacheKind.Newsletter, EmailObject.serializer())

/** Keeps [scan] in place of [replaced], writing only what differs. */
internal suspend fun MailCache.keepScan(
    account: MailAccount,
    scan: LastScan,
    replaced: LastScan?,
) {
    write(account.login.id) {
        if (scan.newsletters != replaced?.newsletters) {
            clear(CacheKind.Newsletter)
            scan.newsletters.forEach { (id, email) ->
                val at = email.received?.toEpochMilliseconds()
                putObject(CacheKind.Newsletter, id, EmailObject.serializer(), email, at)
            }
        }
        if (scan.state != replaced?.state || scan.others != replaced.others) {
            val kept = KeptScan(account.id, NEWSLETTER_PROPERTIES, scan.state, scan.others)
            putValue(SCAN_VALUE, JmapJson.encodeToString(KeptScan.serializer(), kept))
        }
    }
}

/** What [LastScan] keeps beside the newsletters' own rows. */
@Serializable
private class KeptScan(
    val accountId: String,
    val properties: List<String>,
    val state: String,
    val others: Map<String, String>,
)

private const val SCAN_VALUE = "newsletters:scan"
