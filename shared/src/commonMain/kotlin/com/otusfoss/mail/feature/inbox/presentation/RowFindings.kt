package com.otusfoss.mail.feature.inbox.presentation

import com.otusfoss.core.scheduling.CpuScheduler
import com.otusfoss.core.scheduling.WorkPriority
import com.otusfoss.mail.core.codes.domain.SignInCode
import com.otusfoss.mail.core.codes.domain.previewCode
import com.otusfoss.mail.core.mail.mapInParallel
import com.otusfoss.mail.core.mailbox.MailboxRole
import com.otusfoss.mail.core.messages.domain.MailMessage
import com.otusfoss.mail.core.messages.domain.MailScope
import com.otusfoss.mail.core.messages.domain.isVerified
import com.otusfoss.mail.core.tracking.domain.Shipment
import com.otusfoss.mail.core.tracking.domain.mayHaveShipment
import com.otusfoss.mail.core.tracking.domain.previewShipment
import com.otusfoss.mail.feature.inbox.domain.InboxSearch
import com.otusfoss.mail.feature.inbox.domain.InboxSnapshot
import com.otusfoss.mail.feature.inbox.domain.MailQuery
import com.otusfoss.mail.feature.inbox.domain.MailSource
import kotlin.coroutines.CoroutineContext

/**
 * The codes and parcels that rows tell of, worked out on [work] before a list shows them, since
 * reading them on the main thread for a whole Inbox costs frames. A row nobody prepared is read when
 * it is asked for, so what a list shows never depends on this. Only the main thread uses it. It holds
 * mail in memory only, and [clear] drops it when accounts change.
 */
class RowFindings(
    private val trackForwards: Boolean = false,
    private val work: CoroutineContext = CpuScheduler.shared.on(WorkPriority.High),
) {
    private var kept = emptyMap<String, RowFinding>()

    internal fun of(message: MailMessage): RowFinding = known(message) ?: RowFinding(message, trackForwards)

    /** What was found in [message], unless its text or folder has changed since. */
    private fun known(message: MailMessage): RowFinding? = kept[message.id]?.takeIf { it.isOf(message) }

    /** Reads the [rows] about to show. Rows of other lists stay known up to [MOST_KEPT] in all. */
    internal suspend fun prepare(rows: List<MailMessage>) {
        val unread = rows.filter { known(it) == null }
        if (unread.isEmpty()) return
        val found = unread.mapInParallel(work) { it.id to RowFinding(it, trackForwards).readAll() }.toMap()
        val shown = rows.mapNotNull { row -> (found[row.id] ?: kept[row.id])?.let { row.id to it } }.toMap()
        val others = (kept - shown.keys).entries.take((MOST_KEPT - shown.size).coerceAtLeast(0))
        kept = shown + others.associate { it.toPair() }
    }

    fun clear() {
        kept = emptyMap()
    }

    private companion object {
        /** Several long lists. A finding is small beside its mail, which the lists themselves hold. */
        const val MOST_KEPT = 1_000
    }
}

/** What one row tells, each part read once and only when asked for. */
internal class RowFinding(
    message: MailMessage,
    trackForwards: Boolean,
) {
    private val text = RowText(message)

    val code: SignInCode? by lazy { message.previewCode() }

    /** The parcel its preview names, if it gives no code. The user's own junk folders are for the caller to check. */
    val shipment: Shipment? by lazy {
        if (code == null) message.previewShipment(trackForwards = trackForwards) else null
    }

    /** Whether its body is worth a look for a parcel, with the same exception. */
    val mayHaveShipment: Boolean by lazy { message.mayHaveShipment(junk = emptySet()) }

    fun isOf(message: MailMessage): Boolean = text == RowText(message)

    /** Reads every part now, so none is left for the main thread. */
    fun readAll(): RowFinding = also { listOf(it.code, it.shipment, it.mayHaveShipment) }
}

/** All of a message that a [RowFinding] depends on. */
private data class RowText(
    val brandDomain: String?,
    val verified: Boolean,
    val subject: String,
    val preview: String,
    val body: String,
    val emailId: String,
    val mailboxRole: MailboxRole?,
) {
    constructor(message: MailMessage) : this(
        message.sender.brandDomain,
        message.sender.isVerified,
        message.subject,
        message.preview,
        message.body,
        message.emailId,
        message.location.mailboxRole,
    )
}

/** This source, with the codes and parcels of its rows in [findings] before it gives them. */
internal fun MailSource.prepared(findings: RowFindings): MailSource {
    val source = this

    suspend fun InboxSnapshot.prepared() = also { findings.prepare(it.messages) }
    return object : MailSource by source {
        override suspend fun messages(scope: MailScope) = source.messages(scope).prepared()

        override suspend fun messages(
            scope: MailScope,
            query: MailQuery,
        ) = source.messages(scope, query).prepared()

        override suspend fun cached(
            scope: MailScope,
            query: MailQuery,
        ) = source.cached(scope, query).prepared()

        override suspend fun more(
            scope: MailScope,
            query: MailQuery,
        ) = source.more(scope, query).prepared()

        override suspend fun search(
            scope: MailScope,
            query: MailQuery,
            search: InboxSearch,
            limit: Int,
        ) = source.search(scope, query, search, limit).prepared()
    }
}
