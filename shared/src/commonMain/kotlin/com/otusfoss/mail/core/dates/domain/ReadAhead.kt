package com.otusfoss.mail.core.dates.domain

import kotlinx.serialization.Serializable

/**
 * Where reading one login's mail ahead for its dates stands. [state] is the `Email` state followed
 * so far, and [newest] when the newest mail seen arrived, in epoch milliseconds, which is where a
 * server that forgot the state is asked from. [finder] is the version of the finder that reads,
 * and [judge] that of the judge of the days it leaves open; null while there is none.
 * [arrived] are the ids of new mail still to read, and [older] those of the first pass, newest
 * first; null until that pass has listed them. It is kept in the login's cache.
 */
@Serializable
data class ReadAhead(
    val state: String,
    val newest: Long,
    val finder: Int,
    val arrived: List<String> = emptyList(),
    val older: List<String>? = null,
    val judge: Int? = null,
)
