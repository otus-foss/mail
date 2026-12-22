package com.otusfoss.mail.core.dates.domain

import com.otusfoss.core.jmap.JmapJson
import com.otusfoss.mail.core.storage.StoreSpec
import com.otusfoss.mail.core.storage.TextCodec
import kotlinx.serialization.Serializable

/**
 * Where reading one login's mail ahead for its dates stands. [state] is the `Email` state followed
 * so far, and [newest] when the newest mail seen arrived, in epoch milliseconds, which is where a
 * server that forgot the state is asked from. [finder] is the version of the finder that reads.
 * [arrived] are the ids of new mail still to read, and [older] those of the first pass, newest
 * first; null until that pass has listed them.
 */
@Serializable
data class ReadAhead(
    val state: String,
    val newest: Long,
    val finder: Int,
    val arrived: List<String> = emptyList(),
    val older: List<String>? = null,
)

/** Each login's [ReadAhead]. One that is lost starts the first pass again. */
object ReadAheadStore : StoreSpec<String, ReadAhead>(
    "mail_read_ahead",
    TextCodec.Text,
    TextCodec.json(ReadAhead.serializer(), JmapJson),
)
