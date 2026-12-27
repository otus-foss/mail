package com.otusfoss.mail.core.remoteimages.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlin.time.Instant

/**
 * A [MessageKey] as a store's key: the login, then the email, on a line of its own. A login id can
 * hold a line break, an email id cannot.
 */
internal val MESSAGE_KEY_TEXT =
    TextCodec(
        { key: MessageKey -> "${key.loginId}\n${key.emailId}" },
        { text ->
            text.lastIndexOf('\n').takeIf { it >= 0 }?.let { MessageKey(text.take(it), text.drop(it + 1)) }
        },
    )

/**
 * The relay route's queue: one job per message. The image addresses name the recipient to their
 * senders, so the store is sealed like every device store, and it is written at once.
 */
object PrefetchQueueStore : StoreSpec<MessageKey, PrefetchJob>(
    "image_prefetch_queue",
    MESSAGE_KEY_TEXT,
    TextCodec.json(PrefetchJob.serializer(), JmapJson),
    commit = true,
)

/**
 * Each login's `Email` state as the relay route last followed it, apart from the new-mail check's,
 * so neither moves the other on.
 */
object PrefetchStateStore : StoreSpec<String, String>(
    "image_prefetch_states",
    TextCodec.Text,
    TextCodec.Text,
    commit = true,
)

/** The relay route's [PrefetchFacts], under [PREFETCH_FACTS_KEY]. */
object PrefetchFactsStore : StoreSpec<String, PrefetchFacts>(
    "image_prefetch",
    TextCodec.Text,
    TextCodec.json(PrefetchFacts.serializer(), JmapJson),
    commit = true,
)

const val PREFETCH_FACTS_KEY: String = "facts"

/**
 * When the relay route was turned on ([relaySince], epoch milliseconds; null while it is off or
 * before a run saw it on), and the bytes fetched on metered networks on the UTC day [day].
 */
@Serializable
data class PrefetchFacts(
    val relaySince: Long? = null,
    val day: String = "",
    val meteredBytes: Long = 0,
) {
    /** The metered bytes left today at [now]; a new UTC day starts again from [METERED_DAILY_BYTES]. */
    fun meteredLeft(now: Instant): Long = METERED_DAILY_BYTES - on(now).meteredBytes

    /** These facts with [bytes] more fetched on a metered network at [now]. */
    fun charged(
        now: Instant,
        bytes: Long,
    ): PrefetchFacts = on(now).let { it.copy(meteredBytes = it.meteredBytes + bytes) }

    private fun on(now: Instant): PrefetchFacts {
        val today = now.toLocalDateTime(TimeZone.UTC).date.toString()
        return if (day == today) this else copy(day = today, meteredBytes = 0)
    }
}

/** What the relay route may fetch in the background on metered networks each UTC day. */
const val METERED_DAILY_BYTES: Long = 100L * 1024 * 1024
